import re
import unicodedata
from dataclasses import dataclass, field
from decimal import Decimal, InvalidOperation
from datetime import timedelta

from .database import business_day
from .schemas import Draft

ONES = dict(zip("zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(), range(20)))
TENS = dict(zip("twenty thirty forty fifty sixty seventy eighty ninety".split(), range(20, 100, 10)))
REGIONAL = {
    "oru":1,"onnu":1,"irandu":2,"rendu":2,"moonru":3,"moonu":3,"naalu":4,"ainthu":5,"anju":5,
    "aaru":6,"ezhu":7,"ettu":8,"onbadhu":9,"pathu":10,"pattu":10,"pathinaindhu":15,"irupathu":20,
    "aimbathu":50,"nooru":100,"ainooru":500,"aayiram":1000,"rendaayiram":2000,
    "ஒன்று":1,"ஒரு":1,"இரண்டு":2,"மூன்று":3,"ஐந்து":5,"பத்து":10,"பதினைந்து":15,"இருபது":20,
    "ஐம்பது":50,"நூறு":100,"ஐநூறு":500,"ஆயிரம்":1000,"இரண்டாயிரம்":2000,
    "ek":1,"do":2,"teen":3,"char":4,"chaar":4,"paanch":5,"panch":5,"che":6,"saat":7,
    "aath":8,"nau":9,"das":10,"dus":10,"pandrah":15,"bees":20,"pachaas":50,"sau":100,"hazaar":1000,
    "एक":1,"दो":2,"तीन":3,"चार":4,"पाँच":5,"पांच":5,"छह":6,"सात":7,"आठ":8,"नौ":9,
    "दस":10,"पंद्रह":15,"बीस":20,"पचास":50,"सौ":100,"हज़ार":1000,"हजार":1000,
}
SCALES = {"hundred":100,"thousand":1000,"lakh":100000,"sau":100,"hazaar":1000,"सौ":100,
          "हज़ार":1000,"हजार":1000,"nooru":100,"aayiram":1000,"நூறு":100,"ஆயிரம்":1000}
WORDS = ONES | TENS | REGIONAL | SCALES
NUMBER = re.compile(r"(?<![\w.])[-−]?\d(?:[\d,]*\d)?(?:\.\d+)?|[^\W\d_][\w\u0900-\u097f\u0b80-\u0bff]*", re.UNICODE)
UNITS = r"packs?|packets?|cartons?|pouches?|litres?|liters?|bottles?|kg|kilos?|kilograms?|loaves?|loaf|bars?|pieces?|pcs|units?|eggs?|பாக்கெட்டுகள்?|பாக்கெட்|லிட்டர்|கிலோ|पैकेट|पैकेटों|किलो|लीटर|बोतल"
PEOPLE = r"customers?|people|persons?|peru|per|பேர்|வாடிக்கையாளர்கள்|customers-ku|grahak|log|ग्राहक|ग्राहकों|लोग|लोगों"
CURRENCY = r"rupees?|rs\.?|rupaye|rupay|rooba|roobai|ruba|ரூபாய்|रुपये|रुपए|रुपया|रुपए"
MONEY_FIRST = r"₹\s*|(?:rs\.?|inr)\s+"
ALIAS_BODY = r"\w\u0900-\u097f\u0b80-\u0bff"
SALES = r"sold|sale|sell|vithen|vithuten|விற்றேன்|விற்பனை|becha|beche|बेचे|बेचा"
CREDIT = r"credit|kadan|kadanla|கடன்|udhar|udhaar|उधार|owes|on (?:his|her|their|the) tab|pay me later|pay later"
REPAY = r"repaid|repay|repayment|return(?:ed)?|settled|paid (?:me )?back|paid (?:toward|off)|thiruppi|திருப்பி|wapas|वापस|चुकाया"
REASONS = {
    "brand": r"wrong brand|brand unavailable|brand illa|பிராண்ட் இல்லை|ब्रांड नहीं",
    "size": r"wrong size|size unavailable|size illa|அளவு இல்லை|साइज़ नहीं",
    "price": r"price too high|too expensive|rejected price|vilai adhigam|விலை அதிகம்|महंगा|महँगा",
    "not_stocked": r"don't stock|do not stock|never stock|not stocked|we don't carry|we do not carry|वस्तु नहीं रखते",
    "stockout": r"out of stock|ran out|run out|nothing left|none left|didn't have(?: any| enough)?|did not have(?: any| enough)?|stock illa|stock illai|no stock|sold out|unavailable|stock khatam|khatam|nahi tha|नहीं था|खत्म|ஸ்டாக் இல்ல[ைா]?|இருப்பு இல்லை|கையிருப்பு இல்லை|கிடைக்கவில்லை|இல்லை",
}

CONFIRMS = {"yes","confirm","confirm all","save","save all","approve","okay confirm","seri","aama","ஆம்","உறுதி","சரி","हाँ","हां","पुष्टि","theek hai","haan"}
CANCELS = {"cancel","cancel all","cancel everything","discard","stop this","vendam","வேண்டாம்","ரத்து","रद्द","रद्द करो","cancel karo"}
ONE_EACH = {"one each","one packet each","one per customer","one packet per customer","one packet for each customer",
            "oru packet","oru packet each","ஒரு பாக்கெட்","ஒருவருக்கு ஒன்று","ek packet each","ek ek packet","एक पैकेट","एक एक पैकेट"}
UNDO = r"undo|reverse (?:my |the )?last|ரத்து செய் கடைசி|கடைசி பரிவர்த்தனையை நீக்கு|पिछला वापस"
TOMORROW = r"tomorrow|naalaiku|naalaikku|நாளை|நாளைக்கு|kal|कल"

@dataclass
class Parsed:
    drafts: list[Draft] = field(default_factory=list)
    queries: list[dict] = field(default_factory=list)
    warnings: list[str] = field(default_factory=list)


def normalized(value):
    return unicodedata.normalize("NFKC", value).casefold().strip()


def has(pattern, text):
    return bool(re.search(fr"(?<![{ALIAS_BODY}])(?:{pattern})(?![{ALIAS_BODY}])", text))


def informational_question(text):
    return bool(re.match(
        r"(?:(?:hey|hi|please|so)[,\s]+)*(?:what\b|why\b|how\b|which\b|when\b|"
        r"tell me\b|explain\b|(?:can|could|would) you (?:tell|explain|show|suggest)\b|"
        r"(?:should|can|could|would) (?:i|we)\b|(?:did|does|have|has|is|are)\b|do (?:i|we|they|you)\b|"
        r"if\b|(?:imagine|suppose)\b)", text,
    ))


def numbers(text):
    """Yield spans and values, keeping invalid or ambiguous amounts available for readback."""
    tokens = list(NUMBER.finditer(text))
    index = 0
    while index < len(tokens):
        token = tokens[index]
        word = token.group()
        if word[0].isdigit() or word[0] in "-−":
            whole = word.partition(".")[0].lstrip("-−")
            if "," in whole and not re.fullmatch(r"(?:\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})*,\d{3})", whole):
                index += 1
                continue
            try:
                value = Decimal(word.replace(",", "").replace("−", "-"))
            except InvalidOperation:
                index += 1
                continue
            end = token.end()
            if index + 1 < len(tokens):
                following = tokens[index + 1]
                if following.group() in SCALES and text[end:following.start()] in {" ", "-"}:
                    value *= SCALES[following.group()]
                    index += 1
                    end = following.end()
            yield token.start(), end, value
        elif word in WORDS:
            start, total, group = token.start(), 0, 0
            end = token.end()
            while True:
                if word in SCALES:
                    scale = SCALES[word]
                    if scale == 100:
                        group = (group or 1) * scale
                    else:
                        total += (group or 1) * scale
                        group = 0
                else:
                    group += WORDS[word]
                if index + 1 >= len(tokens):
                    break
                following = tokens[index + 1]
                next_word = following.group()
                if text[end:following.start()] not in {" ", "-"}:
                    break
                if (next_word == "and" and (total or group >= 100)
                        and index + 2 < len(tokens) and tokens[index + 2].group() in WORDS):
                    index += 1
                    following = tokens[index + 1]
                    next_word = following.group()
                if next_word not in WORDS:
                    break
                if next_word not in SCALES and group and group < 100 and not (group in TENS.values() and 1 <= WORDS[next_word] <= 9):
                    break
                index += 1
                word, end = next_word, following.end()
            yield start, end, Decimal(total + group)
        index += 1


def has_currency(text, start, end):
    return bool(re.match(fr"\s*(?:{CURRENCY})(?![{ALIAS_BODY}])", text[end:]) or re.search(fr"(?:{MONEY_FIRST})$", text[:start]))


def money(text, bare=False):
    candidates = list(numbers(text))
    for start, end, value in candidates:
        if has_currency(text, start, end):
            if re.search(r"(?:^|\s)(?:minus|negative|माइनस|கழித்து)\s+$", text[:start]):
                return None
            return valid_money(value)
    if bare and len(candidates) == 1:
        start, end, value = candidates[0]
        if (not re.search(r"(?:^|\s)(?:minus|negative|माइनस|கழித்து)\s+$", text[:start])
                and not re.match(fr"\s*(?:{UNITS}|{PEOPLE})(?![{ALIAS_BODY}])", text[end:])):
            return valid_money(value)
    return None


def valid_money(value):
    paise = value * 100
    if 1 <= paise <= 100_000_000 and paise == paise.to_integral_value():
        return int(paise)
    return None


def count(text, target, bare=False, zero=False):
    candidates = [(start, end, number) for start, end, number in numbers(text)
                  if not has_currency(text, start, end)]
    for _, end, number in candidates:
        if re.match(fr"\s*(?:{target})(?![{ALIAS_BODY}])", text[end:]):
            return valid_count(number, zero)
    if bare and len(candidates) == 1:
        return valid_count(candidates[0][2], zero)
    return None


def valid_count(number, zero=False):
    if (0 if zero else 1) <= number <= 10_000 and number == number.to_integral_value():
        return int(number)
    return None


def product_match(text, aliases):
    for alias in sorted(aliases, key=len, reverse=True):
        if has(re.escape(alias), text):
            product = aliases[alias]
            return {"product_id": product.id, "product_name": product.name}
    return {}


def customer_match(text, customers):
    local = {"ரவி":"ravi","रवि":"ravi","மீனா":"meena","मीना":"meena","கவிதா":"kavitha","कविता":"kavitha"}
    for alias, latin in local.items():
        if has(alias, text):
            text += " " + latin
    for name in sorted(customers, key=len, reverse=True):
        if has(re.escape(name), text):
            matches = customers[name]
            fields = {"customer": matches[0].name}
            if len(matches) > 1:
                return fields | {"customer_choices": [{"id": person.id, "name": person.name} for person in matches]}
            return fields | {"customer_id": matches[0].id}
    captured = re.search(r"(?:\b(?:for|to|from)\s+)([^\W\d_]+)|^([^\W\d_]+)(?=\s+(?:\d|₹|owes|took))", text)
    if captured:
        name = captured.group(1) or captured.group(2)
        if name not in WORDS and name not in {"record","add","paid","repay","credit","is","was","it","i","he",
                                               "she","they","you","we","them","someone","customer","this","that"}:
            return {"customer": name.title()[:80]}
    return {}


def unknown_product(text):
    patterns = [
        r"(?:asked for|requested|wanted|need(?:ed)?|for)\s+(?P<label>[\w -]+?)(?:\s*,\s*|\s+)(?:but|out of|was unavailable|unavailable)",
        fr"(?:\d+\s+)?(?:{UNITS})\s+(?:of\s+)?(?P<label>[\w -]+?)(?:\s*,|\s+were|\s+was|\s+unavailable|$)",
        r"^(?P<label>[\w -]+?)\s+(?:was|is|were|are)?\s*(?:out of stock|unavailable)",
    ]
    for pattern in patterns:
        match = re.search(pattern, text)
        if match:
            label = re.sub(r"^(?:\d+|a|an|the|"+ "|".join(WORDS) +r")\s+(?:(?:"+UNITS+r")\s+(?:of\s+)?)?", "", match.group("label")).strip()
            if label and label not in WORDS and label not in {"stock", "customers", "people"}:
                return label.title()[:80]
    return None


def split_commands(text, aliases):
    product_clause = "|".join(re.escape(alias) for alias in aliases if alias)
    named_stockout = fr"|(?:{product_clause})\s+(?:(?:is|was|went|isn't|wasn't)\s+)?(?:out of stock|sold out|unavailable|had run out)" if product_clause else ""
    intent = fr"(?:{SALES}|{CREDIT}|{REPAY}|{TOMORROW}|order|buy|add|check|record|compare|how|remind|update|purchase|[\w-]+\s+(?:\d|owes|paid|took|bought|repaid)|(?:we|i)\s+(?:sold|ran out|didn't have){named_stockout})"
    text = re.sub(fr"\band then\b|\bthen\b|\b(?:and|apram|aur)\s+(?={intent})", ";", text)
    text = re.sub(fr",\s*(?={intent})", lambda matched: ";" if not (matched.start() > 0
                  and text[matched.start()-1].isdigit() and text[matched.end():matched.end()+1].isdigit()) else matched.group(), text)
    return [part.strip(" ,") for part in re.split(r"(?<!\brs)\.(?=\s|$)|[;!?\n।]+", text) if part.strip(" ,")]


def interpret(text, aliases, customers, uncertain=False):
    result = Parsed()
    text = normalized(text).replace("’", "'")
    budget_hint = None
    for part in split_commands(text, aliases)[:15]:
        part_uncertain = uncertain or (bool(re.search(r"\bor\b|அல்லது|या", part)) and len(list(numbers(part)))>1)
        product = product_match(part, aliases)
        quantity = count(part, UNITS, bare=True)
        account = has(CREDIT, part) or has(REPAY, part)
        reason = next((key for key, pattern in REASONS.items() if has(pattern, part)), None)
        question = informational_question(part)
        if product and question and not has(r"why|how (?:can|could|do|should)|what (?:should|could)|suggest|improve|reduce|manage|tomorrow", part) and has(
            r"stock|saleable|on (?:the )?shel(?:f|ves)|(?:still )?have|available|running low|out of|left", part
        ):
            result.queries.append({"type":"stock", **product})
        elif question and has(r"how much|what(?:'s| is)|tell me (?:my|the)", part):
            metric = ("credit" if has(r"owe|owes|owed|outstanding|credit|on the tab", part) else
                      "gross_profit" if has(r"gross profit|profit|margin", part) else
                      "sales" if has(r"sales|take in|bring in|till|turnover|sales made|sold|earn|made", part) else None)
            if metric and not has(r"mean|works?|could|forecast|would|predict|should|cost|per|how do|price", part):
                period = "week" if has(r"week|seven days|7 days", part) else "month" if has(r"month|30 days", part) else "today"
                customer = customer_match(part, customers) if metric == "credit" else {}
                if metric != "sales" or not product:
                    result.queries.append({"type":"metric", "metric":metric, "period":period,
                                           "customer_id":customer.get("customer_id")})
                else:
                    result.warnings.append(part)
            else:
                result.warnings.append(part)
        elif reason and not account and not question:
            people = count(part, PEOPLE)
            quantity = count(part, UNITS, bare=people is None)
            if people and re.search(r"one each|one packet each|ஒவ்வொருவருக்கும்|एक एक", part):
                quantity = people
            compound = re.search(r"\b(?:oat|almond|soy|soya|coconut|goat|powdered|lactose[- ]free)\s+milk\b", part)
            if compound and compound.group() not in aliases:
                product = {"product_name":compound.group().title()}
            elif not product:
                product = {"product_name": unknown_product(part)}
            result.drafts.append(Draft(kind="demand", **product, quantity=quantity, customers=people, reason=reason, uncertain=part_uncertain))
        elif has(UNDO, part) and not question:
            result.drafts.append(Draft(kind="undo"))
        elif has(r"briefing|how is my business|how is business|business today|business eppadi|வியாபாரம் எப்படி|दुकान कैसी|व्यापार कैसा", part):
            result.queries.append({"type": "briefing"})
        elif has(r"compare suppliers|supplier comparison|supplier price|சப்ளையர் விலை|आपूर्तिकर्ता तुलना", part):
            result.queries.append({"type": "suppliers", **product})
        elif has(r"what should i buy|purchase plan|budget|buy with|enna vaanganum|என்ன வாங்க|क्या खरीदूं|बजट", part) and not (
            question and has(r"what does|what is a|mean|explain|why", part)
        ):
            budget = money(part, bare=not product) or budget_hint
            result.queries.append({"type": "plan", "budget":budget, "quantity":count(part, UNITS), **product})
        elif has(r"check stock|stock check|how (?:much|many).*left|how much.*stock|stock irukka|stock kitna|இருப்பு எவ்வளவு|स्टॉक कितना|कितना स्टॉक", part):
            result.queries.append({"type": "stock", **product})
        elif question or (reason and account):
            result.warnings.append(part)
        elif account:
            kind = "repayment" if has(REPAY, part) else "credit"
            sale = product if quantity and has(SALES, part) and kind == "credit" else {}
            result.drafts.append(Draft(kind=kind, **customer_match(part, customers), **sale,
                                       quantity=quantity if sale else None, amount=money(part, bare=True),
                                       due=business_day()+timedelta(days=1) if kind == "credit" and has(TOMORROW, part) else None,
                                       uncertain=part_uncertain))
        elif has(r"remind|reminder|order pannanum|order pannunga|order karna|order tomorrow|ஆர்டர்|ऑर्डर|मंगवाना", part):
            result.drafts.append(Draft(kind="reminder", **product, quantity=quantity,
                                       due=business_day()+timedelta(days=1 if has(TOMORROW, part) else 0), uncertain=part_uncertain))
        elif has(r"supplier purchase|bought from|purchased from|received from|bought.*from|खरीदा.*से|விலைக்கு வாங்கினேன்", part):
            supplier = re.search(r"\bfrom\s+(.+?)(?=\s+(?:at|for|₹)|$)", part)
            result.drafts.append(Draft(kind="purchase", **product, quantity=count(part, UNITS),
                                       supplier=supplier.group(1).title()[:80] if supplier else None,
                                       cost=money(part), uncertain=part_uncertain))
        elif has(r"set stock|update stock|stock count|இருப்பை மாற்று|स्टॉक बदलो", part):
            result.drafts.append(Draft(kind="stock_update", **product, stock_target=count(part, UNITS, bare=True, zero=True), uncertain=part_uncertain))
        elif has(r"add inventory|add stock|received|stock add|இருப்பு சேர்|स्टॉक जोड़ो", part):
            result.drafts.append(Draft(kind="inventory", **product, quantity=quantity, uncertain=part_uncertain))
        elif has(SALES, part):
            result.drafts.append(Draft(kind="sale", **product, quantity=quantity, uncertain=part_uncertain))
        elif has(r"(?:accept|dismiss) recommendation|(?:accept|dismiss) (?:restock|rotate|credit|supplier|overstock|margin)", part):
            item = re.search(r"(restock|rotate|credit|supplier|overstock|margin)", part)
            key = f"{item.group()}:{product['product_id']}" if item and product else ("credit" if item and item.group()=="credit" else None)
            result.drafts.append(Draft(kind="decision", key=key, state="dismissed" if "dismiss" in part else "accepted"))
        elif money(part) and re.fullmatch(r"(?:i have|only|mera budget) .+", part):
            budget_hint = money(part)
        else:
            result.warnings.append(part)
    return result
