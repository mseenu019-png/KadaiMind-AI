"""Fast, shop-scoped replies and draft proposals backed by the ledger."""
import re
from datetime import timedelta
from decimal import Decimal

from .database import business_day
from .operations import active_batches
from .parser import TOMORROW, UNITS, count, has, informational_question, normalized, numbers, valid_money
from .schemas import Draft

PRICE = r"\b(?:sell(?:ing)? price|price|rate|m\.?r\.?p\.?)\b|விலை|பால்வினை|விலையை|कीमत|दाम|रेट"
RAISE = r"\b(?:raise|increase|add|up by|goes up|hike|raised|increased)\b|ஏற்ற|உயர்த்த|அதிகரி|கூட்டு|சேர்|बढ़|जोड़|जोड़"
LOWER = r"\b(?:lower|reduce|decrease|drop by|cut|discount|subtract|reduced)\b|குறை|கழி|घट|कम कर"
SET = r"\b(?:set|change|update|make|new price|will be|now)\b|மாற்ற|ஆகும்|புதிய|बदल|कर दो|नई"
ORDER = r"\b(?:order|reorder|restock)\b|ஆர்டர்|ஆடர்|வாங்கு|ऑर्डर|आर्डर|मंगव"
SUPPLIER = r"\b(?:supplier|wholesaler|wholesale|restock|reorder|reminder|remind)\b|சப்ளையர்|கொள்முதல்|மொத்த|थोक|सप्लायर|आपूर्तिकर्ता|रिमाइंडर"
REQUEST = r"\b(?:customer(?:s)? (?:asks?|asked|wants?|wanted|needs?|needed)|they (?:want|need|asked for))\b|வாடிக்கையாளர்.*(?:கேட்|வேண்)|ग्राहक.*(?:मांग|माँग|चाह)"
STOCK_QUESTION = r"^any .+\b(?:left|available|in stock)\b|இருக்கா|இருக்கிறதா|உள்ளதா|மீதம் எவ்வளவு|कितना बचा|कितने बचे|बचा है\s*\?|स्टॉक में है"
SHORTFALL = r"out of stock|stock illa|no stock|not stocked|stock khatam|இருப்பு இல்லை|கிடைக்கவில்லை|स्टॉक खत्म|out of.+stock"
LOW_TRUST_ACTION = r"\b(?:record|save|place|submit|send|pay|receive|processed|ordered|dispatch)\b|பதிவு|செய்துவிடு|அனுப்பு|सेव|भेज|दर्ज"


def language_index(language):
    return {"en": 0, "ta": 1, "tanglish": 1, "hi": 2, "hinglish": 2}[language]


def say(language, en, ta, hi):
    return (en, ta, hi)[language_index(language)]


def rupees(value):
    if value is None:
        return "—"
    return f"₹{Decimal(value) / 100:,.2f}".removesuffix(".00")


def products_mentioned(text, aliases):
    text = re.sub(r"பாலின்|பாலுக்கான|பால்விலை|பால்வினை", "பால் விலை", text)
    ids = {}
    for alias in sorted(aliases, key=len, reverse=True):
        pattern = fr"(?<![\w\u0900-\u097f\u0b80-\u0bff]){re.escape(alias)}(?![\w\u0900-\u097f\u0b80-\u0bff])"
        if re.search(pattern, text):
            product = aliases[alias]
            ids[product.id] = product
            # Catalog aliases such as "milk" are often nested in "toned milk".
            text = re.sub(pattern, " ", text)
    return ids


def focus_product(text, aliases, history):
    current = products_mentioned(text, aliases)
    if current:
        return next(iter(current.values())) if len(current) == 1 else None
    for turn in reversed(history):
        if turn.role != "user":
            continue
        previous = products_mentioned(normalized(turn.text), aliases)
        if previous:
            return next(iter(previous.values())) if len(previous) == 1 else None
    return None


def observation(db, product, requested=None):
    if not product:
        return None
    stock = sum(batch.quantity for batch in active_batches(db, product))
    result = {"product_id": product.id, "product": product.name, "unit": product.unit,
              "available": stock, "price": product.price}
    if requested is not None:
        result.update(requested=requested, shortfall=max(0, requested-stock))
    return result


def answer(kind, text, shop=None, choices=()):
    return {"type": kind, "text": text, "shop": shop, "choices": list(choices)}


def product_prompt(language, shop=None):
    return answer("clarification", say(language, "Which product do you mean?", "எந்தப் பொருளைப் பற்றிச் சொல்கிறீர்கள்?",
                                       "आप किस सामान की बात कर रहे हैं?"), shop)


def price_turn(text, product, shop, language, uncertain):
    if re.search(r"\b(?:cost price|unit cost|supplier price|purchase price|m\.?r\.?p\.?)\b|அடக்க விலை|கொள்முதல் விலை|खरीद मूल्य|लागत|एमआरपी", text):
        return answer("clarification", say(language, "Are you asking about the selling price or the cost to buy this product?",
                                           "விற்பனை விலையா அல்லது கொள்முதல் விலையா?",
                                           "आप बिक्री कीमत पूछ रहे हैं या खरीद की लागत?"), shop), None
    change = re.search(fr"{RAISE}|{LOWER}|{SET}", text)
    if not change or (informational_question(text) and not re.search(r"\b(?:can|could|would) you (?:raise|lower|set|change|increase|update)\b", text)):
        if not product:
            return product_prompt(language), None
        price = rupees(product.price)
        return answer("price", say(language, f"The recorded selling price for {product.name} is {price}.",
                                  f"{product.name} விற்பனை விலை {price}.", f"{product.name} की दर्ज बिक्री कीमत {price} है।"), shop), None
    if not product:
        return product_prompt(language), None
    extracted = [(start, end, value) for start, end, number in numbers(text) if (value := valid_money(number)) is not None]
    values = list(dict.fromkeys(value for _, _, value in extracted))
    prior = re.search(r"\b(?:from|was|used to be|previously|old price|already)\b|ஏற்கனவே|முந்தைய|पहले|पुरानी", text)
    before = next((value for start, _, value in extracted if prior and start >= prior.end()), None)
    target = next((value for start, _, value in extracted
                   if re.search(r"\bto(?:\s+₹|\s+(?:rs\.?|rupees?|inr))?\s*$", text[:start])), None)
    delta = next((value for start, _, value in extracted
                  if re.search(r"\bby(?:\s+₹|\s+(?:rs\.?|rupees?|inr))?\s*$", text[:start])), None)
    relative = bool(re.search(fr"{RAISE}|{LOWER}", text)) and (target is None or delta is not None)
    proposal = None
    extras = []
    base = before or product.price
    if relative:
        if delta is None and values:
            delta = next((value for _, _, value in extracted if value != before), None)
        direction = -1 if re.search(LOWER, text) else 1
        amount = base + direction*delta if base is not None and delta is not None else None
        if amount is not None and 0 < amount <= 100_000_000:
            proposal = amount
        extras = [value for value in values if value not in {before, delta, proposal}]
        if target is not None and target != proposal and target not in extras:
            extras.append(target)
    else:
        proposal = target or (values[-1] if values and (len(values) == 1 or before) else None)
        extras = [value for value in values if value not in {before, proposal}]
    mismatch = before is not None and before != product.price
    needs_review = uncertain or bool(extras) or mismatch or proposal is None
    calculation = ""
    if relative and delta and proposal is not None:
        sign = "−" if re.search(LOWER, text) else "+"
        calculation = f"{rupees(base)} {sign} {rupees(delta)} = {rupees(proposal)}. "
    if extras or mismatch:
        detail = " and ".join(map(rupees, extras))
        message = ""
        if extras:
            message += say(language, f"I also heard {detail}. ", f"{detail} என்றும் கேட்டேன். ", f"मुझे {detail} भी सुनाई दिया। ")
        if mismatch:
            current = rupees(product.price)
            message += say(language, f"The catalog shows {current}. ", f"பொருள் பட்டியலில் {current} உள்ளது. ", f"सूची में दर्ज कीमत {current} है। ")
        reply = calculation + message + say(language, "Tell me the final selling price or enter it in the draft.",
                                           "இறுதி விற்பனை விலையைச் சொல்லுங்கள் அல்லது வரைவில் உள்ளிடுங்கள்.",
                                           "अंतिम बिक्री कीमत बताएँ या ड्राफ़्ट में भरें।")
    elif proposal is not None:
        reply = calculation + say(language, f"Proposed selling price for {product.name} is {rupees(proposal)}.",
                                 f"{product.name} பரிந்துரைக்கப்பட்ட விற்பனை விலை {rupees(proposal)}.",
                                 f"{product.name} की प्रस्तावित बिक्री कीमत {rupees(proposal)} है।")
    else:
        reply = say(language, f"What should the final selling price for {product.name} be?",
                    f"{product.name} புதிய விற்பனை விலை என்ன?", f"{product.name} की नई बिक्री कीमत क्या होनी चाहिए?")
    draft = Draft(kind="price_update", product_id=product.id, product_name=product.name, price=proposal, uncertain=needs_review)
    return answer("clarification" if needs_review else "price", reply, shop), draft


def shop_turn(db, request, aliases):
    text = normalized(request.transcript).replace("’", "'")
    language = request.language
    price = bool(re.search(PRICE, text))
    request_qty = bool(re.search(REQUEST, text)) and not re.search(SHORTFALL, text)
    order = bool(re.search(ORDER, text))
    stock_question = bool(re.search(STOCK_QUESTION, text))
    # Leave multi-action messages and explicit ledger operations to the existing parser.
    if not (price or request_qty or order or stock_question) or (not price and (";" in text or re.search(r"[.!?।](?=\s+\w)", text))):
        return None
    if price and not re.search(fr"{RAISE}|{LOWER}|{SET}", text) and not (
            informational_question(text) or re.search(r"^price of\b|என்ன|எவ்வளவு|कितन[ाीे]|क्या", text)):
        return None
    if order and re.search(r"\b(?:customer paid|sold|received|delivered|cancel|check|status|expenses)\b", text):
        return None
    product = focus_product(text, aliases, request.history)
    quantity = count(text, UNITS, bare=True) if not price else None
    shop = observation(db, product, quantity if request_qty and not order else None)
    if price:
        return price_turn(text, product, shop, language, request.uncertain)
    if not product:
        return product_prompt(language), None
    if stock_question and not (request_qty or order):
        available = shop["available"]
        return answer("stock", say(language, f"{product.name} has {available} saleable units.",
                                   f"{product.name} விற்பனைக்கு {available} உள்ளது.",
                                   f"{product.name} की {available} इकाइयाँ बिक्री के लिए उपलब्ध हैं।"), shop), None
    if quantity is None:
        reply = say(language, "How many units?", "எத்தனை பொருட்கள்?", "कितनी इकाइयाँ चाहिए?")
        return answer("clarification", reply, shop), None
    if order:
        if re.search(SUPPLIER, text):
            due = business_day() + timedelta(days=1 if has(TOMORROW, text) else 0)
            draft = Draft(kind="reminder", product_id=product.id, product_name=product.name, quantity=quantity,
                          due=due, uncertain=request.uncertain)
            reply = say(language, "I can save a restock reminder after you confirm. Nothing has been sent to a supplier.",
                        "உறுதிசெய்த பின் மறுகொள்முதல் நினைவூட்டலைச் சேமிக்கலாம். சப்ளையருக்கு எதுவும் அனுப்பப்படவில்லை.",
                        "पुष्टि के बाद स्टॉक मँगाने का रिमाइंडर सहेज सकता हूँ। सप्लायर को कुछ नहीं भेजा गया है।")
            return answer("order", reply, shop), draft
        reply = say(language, f"Do you mean a customer sale of {quantity} {product.name}, or a restock reminder?",
                    f"{quantity} {product.name} விற்பனையைப் பதிவு செய்ய வேண்டுமா, அல்லது மறுகொள்முதல் நினைவூட்டலா?",
                    f"{quantity} {product.name} की बिक्री दर्ज करनी है या स्टॉक मँगाने का रिमाइंडर बनाना है?")
        choices = [
            {"label": "Record sale", "transcript": f"Record sale of {quantity} {product.name}"},
            {"label": "Set restock reminder", "transcript": f"Set a restock reminder for {quantity} {product.name}"},
        ] if not request.uncertain else []
        return answer("order", reply, shop, choices), None
    if request.uncertain:
        return answer("clarification", say(language, "How many units did the customer ask for?",
                                           "வாடிக்கையாளர் எத்தனை பொருட்கள் கேட்டார்?", "ग्राहक ने कितनी इकाइयाँ माँगीं?"),
                      observation(db, product)), None
    units, short = shop["available"], shop["shortfall"]
    reply = say(language, f"{product.name}: {units} available for the request of {quantity}. " +
                (f"You’re short by {short}." if short else "There’s enough stock."),
                f"{product.name}: கேட்டது {quantity}; இருப்பு {units}. " +
                (f"மேலும் {short} தேவை." if short else "போதுமான இருப்பு உள்ளது."),
                f"{product.name}: माँग {quantity}, उपलब्ध {units}। " +
                (f"{short} कम हैं।" if short else "स्टॉक पर्याप्त है।"))
    return answer("availability", reply, shop), None


def workflow_guard(text, language):
    key = normalized(text)
    if re.search(fr"{LOW_TRUST_ACTION}|{ORDER}", key) and not informational_question(key):
        return say(language, "I couldn’t verify the action you want. Tell me the product and what you want to record.",
                   "எந்தச் செயலைப் பதிவு செய்ய வேண்டும் என்பது தெளிவாகவில்லை. பொருளையும் செயலையும் சொல்லுங்கள்.",
                   "कार्रवाई स्पष्ट नहीं हुई। सामान का नाम और क्या दर्ज करना है, बताइए।")
    return None


def invented_receipt(text):
    return bool(re.search(
        r"\b(?:i(?:'ve| have)?\s+(?:(?:successfully )?(?:processed|placed|ordered|saved|recorded|updated|changed|confirmed|submitted|sent))|"
        r"(?:order|sale|price|stock|reminder)\b.{0,45}\b(?:has been|is now)\s+(?:processed|placed|saved|recorded|updated|changed|confirmed|sent))\b"
        r"|(?:மாற்றப்பட்டுள்ளது|பதிவு செய்யப்பட்டது|ஆர்டர் செய்யப்பட்டது|சேமிக்கப்பட்டது)"
        r"|(?:कर दिया गया|दर्ज कर दी|भेज दिया गया|कर दिया है)", normalized(text),
    ))
