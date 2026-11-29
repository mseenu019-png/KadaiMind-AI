import re
from uuid import uuid4

from sqlalchemy import func, select

from .analytics import Snapshot
from .models import Audit, Customer, Operation, Product, ProductAlias, VoiceSession
from .operations import BusinessError, audit, last_action, missing_fields, owned, prepare_values, require
from .parser import CONFIRMS, ONE_EACH, UNITS, count, has, interpret, money, normalized, numbers
from .schemas import Draft
from .shop_voice import focus_product, shop_turn

PROMPTS = {
    "en": {"quantity":"How many units did they request?", "one":"Did each customer request one {product} {unit}?",
           "product_name":"Which product?", "amount":"What was the amount in rupees?", "customer":"Which customer?",
           "customer_id":"Which customer account?", "cost":"What was the cost per unit in rupees?",
           "stock_target":"What is the new stock count?", "due":"What is the due date?",
           "supplier":"Which supplier?", "target":"There is no eligible action to undo.", "key":"Which recommendation?",
           "price":"Enter the intended selling price in rupees."},
    "ta": {"quantity":"எத்தனை பொருட்கள் தேவை?", "one":"ஒவ்வொருவரும் ஒரு {product} பாக்கெட் கேட்டார்களா?",
           "product_name":"எந்தப் பொருள்?", "amount":"தொகை எத்தனை ரூபாய்?", "customer":"எந்த வாடிக்கையாளர்?",
           "customer_id":"எந்த வாடிக்கையாளர் கணக்கு?", "cost":"ஒரு பொருளின் விலை எத்தனை ரூபாய்?",
           "stock_target":"புதிய இருப்பு எவ்வளவு?", "due":"கடைசி தேதி என்ன?",
           "supplier":"எந்தச் சப்ளையர்?", "target":"மாற்றக்கூடிய பதிவு இல்லை.", "key":"எந்தப் பரிந்துரை?",
           "price":"சரியான விற்பனை விலையை ரூபாயில் உள்ளிடுங்கள்."},
    "hi": {"quantity":"कितनी इकाइयाँ माँगी गईं?", "one":"क्या हर ग्राहक ने {product} का एक पैकेट माँगा?",
           "product_name":"कौन सा उत्पाद?", "amount":"राशि कितने रुपये है?", "customer":"कौन सा ग्राहक?",
           "customer_id":"कौन सा ग्राहक खाता?", "cost":"प्रति इकाई लागत कितने रुपये है?",
           "stock_target":"स्टॉक की नई संख्या क्या है?", "due":"अंतिम तारीख क्या है?",
           "supplier":"कौन सा आपूर्तिकर्ता?", "target":"पलटने के लिए कोई रिकॉर्ड उपलब्ध नहीं है.", "key":"कौन सा सुझाव?",
           "price":"सही बिक्री कीमत रुपये में भरें।"},
}


def base_lang(language):
    return {"tanglish":"ta", "hinglish":"hi"}.get(language, language)


def catalog_words(db, shop_id):
    inventory = list(db.scalars(select(Product).where(Product.shop_id == shop_id)))
    products = {p.id:p for p in inventory}
    aliases = {normalized(p.name):p for p in inventory}
    aliases.update({a.alias: products[a.product_id] for a in db.scalars(select(ProductAlias).where(ProductAlias.shop_id == shop_id))})
    customers = {}
    for c in db.scalars(select(Customer).where(Customer.shop_id == shop_id).order_by(Customer.id)):
        for name in {normalized(c.name), c.alias} - {None}:
            customers.setdefault(name, []).append(c)
    return aliases, customers


def find_session(db, shop_id, given_id):
    session = db.get(VoiceSession, str(given_id))
    require(not session or session.shop_id == shop_id, "Voice session is unavailable.")
    return session


def operations(db, session_id):
    return list(db.scalars(select(Operation).where(Operation.session_id == session_id).order_by(Operation.position, Operation.id)))


def create_session(db, shop_id, request_id, transcript, language, source):
    session = find_session(db, shop_id, request_id)
    if session:
        return session, False
    session = VoiceSession(id=str(request_id), shop_id=shop_id, transcript=transcript, language=language, source=source)
    db.add(session)
    db.flush()
    return session, True


def create_op(db, session, draft, position):
    prepared = prepare_values(db, session.shop_id, draft)
    op = Operation(id=str(uuid4()), session_id=session.id, kind=prepared.kind, data=prepared.compact(), position=position)
    db.add(op)
    db.flush()
    return op


def view(db, op, language):
    draft = Draft.model_validate(op.data)
    missing = missing_fields(draft)
    prompts = PROMPTS.get(base_lang(language), PROMPTS["en"])
    question = prompts.get(missing[0]) if missing and op.status == "pending" else None
    product = db.get(Product, draft.product_id) if draft.product_id else None
    if question and missing[0] == "quantity" and draft.customers and draft.product_name:
        question = prompts["one"].format(product=draft.product_name.lower() if language=="en" else draft.product_name,
                                         unit=product.unit if product else "item")
    preview = {}
    if draft.kind == "demand" and product and draft.quantity:
        preview = {"estimated_revenue": product.price * draft.quantity if product.price is not None else None,
                   "estimated_profit": (product.price-product.cost)*draft.quantity if product.price is not None and product.cost is not None else None}
    if draft.kind == "undo" and draft.target:
        target = db.get(Operation, str(draft.target))
        if target:
            preview = {"target_kind":target.kind, "target_data":target.data}
    return {"id":op.id, "session_id":op.session_id, "kind":op.kind, "data":op.data, "status":op.status,
            "version":op.version, "missing":missing, "question":question, "preview":preview, "result":op.result}


def adjust(db, session, op, values):
    require(op.status == "pending", "This draft is no longer editable.")
    draft = Draft.model_validate(op.data)
    values = dict(values)
    if "product_name" in values:
        product = catalog_words(db, session.shop_id)[0].get(normalized(values["product_name"]))
        values["product_id"] = product.id if product else None
    if "customer" in values:
        values |= {"customer_id":None, "customer_choices":None}
    edited = Draft.model_validate(draft.model_dump() | values)
    if set(values) & {"amount","quantity","cost","stock_target","price"}:
        edited.uncertain = False
    op.data = prepare_values(db, session.shop_id, edited).compact()
    op.version += 1
    audit(db, session.shop_id, op, "correct", {"kind":op.kind, "data":op.data}, session.transcript)
    return op


def conversational_reply(db, session, transcript, uncertain=False):
    if uncertain:
        return False
    key = normalized(transcript).strip(".,!?। ")
    pending = [o for o in operations(db, session.id) if o.status == "pending"]
    if not pending:
        return False
    if re.match(r"remove |delete |drop ", key):
        tail = re.sub(r"^(?:remove|delete|drop) (?:the )?| (?:entry|action)$", "", key)
        matches = [o for o in pending if tail in normalized(o.data.get("product_name") or o.data.get("customer") or o.kind)]
        if len(matches) == 1:
            op = matches[0]
            op.status, op.version = "cancelled", op.version+1
            audit(db, session.shop_id, op, "cancel", {"kind":op.kind}, transcript)
            return True
    edit = has(r"change|meant|make it|correct|actually|instead|மாற்று|बदलो", key)
    text = re.split(r"\bnot\b|\binstead of\b", key)[0].strip(" ,.")
    amount = money(text, bare=True)
    quantity = count(text, UNITS, bare=True)
    remainder = text
    spans = list(numbers(text))
    for start, end, _ in reversed(spans):
        remainder = remainder[:start] + remainder[end:]
    short_answer = not re.sub(fr"(?:^|\s)(?:{UNITS}|rupees?|please|it was|there were|each|per person|per customer|total)(?=\s|$)|[₹,.\s]",
                              "", remainder)
    short_price = len(spans) == 1 and re.fullmatch(
        r"\s*(?:set it to|make it|it should be|final price|விலை|कीमत)?\s*(?:₹|rs\.?|rupees?|ரூபாய்|रुपये?)?\s*"
        r"(?:rupees?|ரூபாய்|रुपये?)?\s*(?:please|தான்|மட்டும்|ही)?\s*", remainder,
    )
    targets = []
    for op in pending:
        draft = Draft.model_validate(op.data)
        missing = missing_fields(draft)
        if draft.customers and "quantity" in missing and (key in ONE_EACH or key in CONFIRMS):
            adjust(db, session, op, {"quantity":draft.customers})
            return True
        if draft.kind == "price_update" and short_price and amount and ("price" in missing or edit):
            targets.append((op, {"price":amount}))
            continue
        if not (short_answer or edit):
            continue
        if ("amount" in missing or edit and has(r"amount|rupees|தொகை|राशि", key)) and draft.kind in {"credit","repayment"} and amount:
            targets.append((op, {"amount":amount}))
        elif ("quantity" in missing or edit) and draft.kind not in {"credit","repayment","undo","decision","price_update"} and quantity:
            total = quantity * draft.customers if draft.customers and has(r"each|per person|per customer", key) else quantity
            if total <= 10_000:
                targets.append((op, {"quantity":total}))
    if len(targets) > 1:
        targets = [(op, value) for op, value in targets if any(
            label and has(re.escape(normalized(label)), key) for label in (op.data.get("product_name"), op.data.get("customer"))
        )]
    if len(targets) == 1:
        op, value = targets[0]
        adjust(db, session, op, value)
        return True
    return False


def render_session(db, session, queries=None, warnings=None):
    found = operations(db, session.id)
    return {"id":session.id, "language":session.language, "source":session.source,
            "transcript":session.transcript, "operations":[view(db, op, session.language) for op in found],
            "queries":queries or [], "warnings":warnings or [], "mode":"deterministic"}


def interpret_request(db, shop_id, request):
    parent = find_session(db, shop_id, request.session_id) if request.session_id else None
    prior = find_session(db, shop_id, request.request_id)
    if prior:
        if parent and parent.id != prior.id:
            if not operations(db, prior.id):
                aliases, _ = catalog_words(db, shop_id)
                if shop_turn(db, request, aliases) is None:
                    return render_session(db, parent)
        if operations(db, prior.id):
            return render_session(db, prior)
    aliases, customers = catalog_words(db, shop_id)
    recognized = shop_turn(db, request, aliases)
    if recognized:
        session, created = create_session(db, shop_id, request.request_id, request.transcript, request.language, request.source)
        response, draft = recognized
        superseded = []
        if created and draft:
            create_op(db, session, draft, 0)
            if parent and draft.kind == "price_update":
                for previous in operations(db, parent.id):
                    if previous.status == "pending" and previous.kind == draft.kind and previous.data.get("product_id") == draft.product_id:
                        previous.status, previous.version = "cancelled", previous.version+1
                        audit(db, shop_id, previous, "cancel", {"kind": previous.kind, "reason": "new_price_draft"}, request.transcript)
                        superseded.append(view(db, previous, session.language))
        result = render_session(db, session, [response])
        result["operations"].extend(superseded)
        return result
    if parent and not prior and conversational_reply(db, parent, request.transcript, request.uncertain):
        create_session(db, shop_id, request.request_id, request.transcript, request.language, request.source)
        return render_session(db, parent)
    session, created = create_session(db, shop_id, request.request_id, request.transcript, request.language, request.source)
    parsed = interpret(session.transcript, aliases, customers, request.uncertain)
    if created:
        for index, draft in enumerate(parsed.drafts):
            create_op(db, session, draft, index)
    result = render_session(db, session, warnings=parsed.warnings)
    if parsed.queries:
        snapshot = Snapshot(db, shop_id)
        focus = focus_product(normalized(session.transcript), aliases, request.history)
        for query in parsed.queries:
            if query["type"] == "stock" and not query.get("product_id") and focus:
                query["product_id"] = focus.id
        result["queries"] = [answer(snapshot, query, session.language) for query in parsed.queries]
    return result


def rupees(value):
    return f"₹{value/100:,.2f}".removesuffix(".00")


def answer(snapshot, query, language):
    kind = query["type"]
    lang = base_lang(language)
    if kind == "metric":
        metric, period = query["metric"], query["period"]
        account = next((c for c in snapshot.accounts() if c["id"] == query["customer_id"]), None) if query["customer_id"] else None
        labels = {"sales":("Recorded sales", "பதிவான விற்பனை", "दर्ज बिक्री"),
                  "gross_profit":("Gross profit", "மொத்த லாபம்", "सकल लाभ"),
                  "credit":("Outstanding customer balance", "நிலுவைக் கடன்", "ग्राहक का बकाया")}
        index = {"en": 0, "ta": 1, "hi": 2}[lang]
        label = labels[metric][index]
        totals = snapshot.dashboard(period)["totals"]
        value = rupees(account["balance"] if account else totals[metric])
        timeframe = {"today":("today", "இன்று", "आज"), "week":("over the last 7 days", "கடந்த 7 நாட்கள்", "पिछले 7 दिन"),
                     "month":("over the last 30 days", "கடந்த 30 நாட்கள்", "पिछले 30 दिन")}[period][index]
        suffix = f" ({account['name']})" if account else ""
        if metric != "credit":
            suffix = f" · {timeframe}"
        return {"type":kind, "text":f"{label}{suffix} · {value}."}
    if kind == "briefing":
        dashboard = snapshot.dashboard("today")
        values = dashboard["totals"]
        sales, missed, credit = [rupees(values[k]) for k in ("sales","missed_revenue","credit")]
        low = ", ".join(p["name"] for p in dashboard["low"][:3]) or {"en":"none","ta":"இல்லை","hi":"कोई नहीं"}[lang]
        risk = rupees(dashboard["risk_total"])
        best = next(iter(dashboard["recommendations"]), None)
        action = best["facts"].get("product", "") if best else ""
        changes = [x for x in snapshot.supplier_prices() if (x["change"] or 0)>0]
        supplier = (f"{changes[0]['product']} +{rupees(changes[0]['change'])}" if changes else
                    {"en":"no increase recorded","ta":"உயர்வு இல்லை","hi":"कोई वृद्धि दर्ज नहीं"}[lang])
        priority = {"en":"Review " + action if action else "Review your latest activity.",
                    "ta":action + " இருப்பைப் பாருங்கள்." if action else "சமீபத்திய பதிவுகளைப் பாருங்கள்.",
                    "hi":action + " की समीक्षा करें।" if action else "हाल के रिकॉर्ड देखें।"}[lang]
        text = {"en":f"Recorded sales {sales}. Estimated missed sales {missed}. Outstanding credit {credit}. Low stock {low}. Expiry risk {risk}. Supplier costs: {supplier}. {priority}",
                "ta":f"பதிவான விற்பனை {sales}. தவறிய விற்பனை மதிப்பீடு {missed}. நிலுவைக் கடன் {credit}. குறைந்த இருப்பு {low}. காலாவதி ஆபத்து {risk}. சப்ளையர் விலை {supplier}. {priority}",
                "hi":f"दर्ज बिक्री {sales}। छूटी बिक्री का अनुमान {missed}। बकाया उधार {credit}। कम स्टॉक {low}। समाप्ति का जोखिम {risk}। आपूर्तिकर्ता लागत {supplier}। {priority}"}[lang]
        return {"type":kind, "text":text}
    if kind == "stock":
        product = snapshot.products.get(query.get("product_id"))
        if product:
            quantity = snapshot.stock[product.id]
            text = {"en":f"{product.name} has {quantity} saleable units.", "ta":f"{product.name} இருப்பு {quantity}.",
                    "hi":f"{product.name} की {quantity} बिक्री योग्य इकाइयाँ हैं।"}[lang]
        else:
            text = {"en":"Which catalog product should I check?", "ta":"எந்தப் பொருளின் இருப்பைப் பார்க்க வேண்டும்?",
                    "hi":"किस उत्पाद का स्टॉक देखें?"}[lang]
        observation = {"product_id":product.id,"product":product.name,"unit":product.unit,
                       "available":quantity,"price":product.price} if product else None
        return {"type":kind, "text":text, "shop":observation}
    if kind == "plan":
        if not query["budget"]:
            return {"type":kind, "text":{"en":"What is your purchase budget in rupees?", "ta":"கொள்முதல் பட்ஜெட் எத்தனை ரூபாய்?",
                                         "hi":"खरीद बजट कितने रुपये है?"}[lang]}
        product, quantity = query.get("product_id"), query.get("quantity")
        plan = snapshot.plan(query["budget"], product, quantity)
        spent, remaining = rupees(plan["spent"]), rupees(plan["remaining"])
        return {"type":kind, "budget":query["budget"], "product_id":product, "quantity":quantity, "text":{"en":f"Estimated purchase cost {spent}. Budget left {remaining}.",
                "ta":f"மதிப்பிட்ட கொள்முதல் செலவு {spent}. மீதம் {remaining}.", "hi":f"अनुमानित खरीद {spent}। बजट शेष {remaining}।"}[lang]}
    suppliers = [x for x in snapshot.supplier_prices() if not query.get("product_id") or x["product_id"]==query["product_id"]]
    comparison = ", ".join(f"{x['product']} · {x['supplier']} {rupees(x['current'])}" for x in suppliers[:4])
    return {"type":kind, "text":comparison or {"en":"No comparable purchases yet.", "ta":"ஒப்பிட கொள்முதல் பதிவுகள் இல்லை.",
                                              "hi":"तुलना के लिए खरीद रिकॉर्ड उपलब्ध नहीं हैं।"}[lang]}
