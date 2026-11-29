from concurrent.futures import ThreadPoolExecutor
from datetime import timedelta
from uuid import uuid4

import pytest
from fastapi.testclient import TestClient

from app.database import business_day
from app.main import create_app
from app.parser import money, numbers

EXAMPLE = "Innaiku ten customers milk kettanga, stock illa. Ravi 500 rupees kadan vangirukan. Naalaiku 20 milk packets order pannanum."


@pytest.fixture
def client(tmp_path):
    app = create_app(f"sqlite:///{tmp_path / 'shop.db'}")
    with TestClient(app) as client:
        assert client.post("/api/session/demo").status_code == 200
        yield client


def send(client, transcript, **extra):
    params = {"transcript":transcript, "request_id":str(uuid4()), **extra}
    response = client.post("/api/voice/interpret", json=params)
    assert response.status_code==200, response.text
    return response.json()


def patch(client, op, **data):
    response = client.patch(f"/api/voice/operations/{op['id']}", json={"version":op["version"], **data})
    assert response.status_code==200, response.text
    return response.json()


def prepare(client, kind, **data):
    response = client.post("/api/voice/prepare", json={"request_id":str(uuid4()), "draft":{"kind":kind, **data}})
    assert response.status_code==200, response.text
    return response.json()


def choose(client, *ops, action="confirm", ok=True):
    response = client.post(f"/api/voice/{action}", json={"operations":[{k:op[k] for k in ("id","version")} for op in ops]})
    if ok:
        assert response.status_code==200, response.text
        return response.json()["operations"]
    return response


def snapshot(client):
    return client.get("/api/dashboard").json()["totals"]


def products(client):
    return {p["name"]:p for p in client.get("/api/inventory").json()["products"]}


def test_voice_stock_followup_order_and_tamil_price_are_grounded(client, monkeypatch):
    def unexpected_model(*args, **kwargs):
        pytest.fail("Stock, order and price requests should not wait on the model")

    monkeypatch.setattr("app.conversation.local_request", unexpected_model)
    milk = products(client)["Milk"]
    choose(client, prepare(client, "price_update", product_id=milk["id"], price=2800))
    stock_question = "Do I still have milk on the shelf?"
    history = [{"role":"user", "text":stock_question}]
    stock = send(client, stock_question, converse=True)["queries"][0]["shop"]
    assert (stock["available"], stock["price"]) == (4, 2800)
    tamil_stock = send(client, "கடையில் பால் இருக்கா?", source="speech", language="ta", converse=True)
    assert tamil_stock["queries"][0]["shop"]["available"] == 4
    follow_up = send(client, "Customer asks for 10", history=history, converse=True)
    assert not follow_up["operations"]
    assert (follow_up["queries"][0]["shop"]["requested"], follow_up["queries"][0]["shop"]["shortfall"]) == (10, 6)

    order = send(client, "Put the order of 2 milk right now", history=history, converse=True)
    assert not order["operations"]
    sale, reminder = order["queries"][0]["choices"]
    assert products(client)["Milk"]["stock"] == 4
    supplier = send(client, reminder["transcript"], converse=True)
    assert supplier["operations"][0]["kind"] == "reminder"
    assert "Nothing has been sent" in supplier["queries"][0]["text"]
    assert products(client)["Milk"]["stock"] == 4
    ledger_sale = send(client, sale["transcript"], converse=True)["operations"][0]
    assert ledger_sale["kind"] == "sale" and ledger_sale["data"]["quantity"] == 2
    assert products(client)["Milk"]["stock"] == 4
    sold = choose(client, ledger_sale)[0]
    assert sold["result"]["revenue"] == 5600

    raise_price = "பால் விலை ரூபாய் ஐந்து ஏற்றப்படுகிறது"
    first = send(client, raise_price, source="speech", language="ta", converse=True)
    first_draft = first["operations"][0]
    assert first_draft["data"]["price"] == 3300
    assert "₹28 + ₹5 = ₹33" in first["queries"][0]["text"]
    assert products(client)["Milk"]["price"] == 2800
    correction = send(client, "ஏற்கனவே அதனுடைய விலை 28 ரூபாய் இப்பொழுது நான் ஐந்து ரூபாய் 27 ரூபாய் உடன் சேர்கிறேன் அப்போ என்றால் பால்வினை 33 ரூபாய் உனக்கு புரிந்ததா",
                      source="speech", language="ta", converse=True, session_id=first["id"], history=[{"role":"user", "text":raise_price}])
    draft, superseded = correction["operations"]
    assert superseded["id"] == first_draft["id"] and superseded["status"] == "cancelled"
    assert "₹28 + ₹5 = ₹33" in correction["queries"][0]["text"] and "₹27" in correction["queries"][0]["text"]
    assert draft["missing"] == ["price"]
    assert choose(client, draft, ok=False).status_code == 409
    assert products(client)["Milk"]["price"] == 2800

    updated = send(client, "33 ரூபாய் தான்", source="speech", language="ta", converse=True, session_id=draft["session_id"])["operations"][0]
    assert updated["id"] == draft["id"] and not updated["missing"]
    assert client.get("/api/dashboard").json()["voice_activity"][0]["kind"] == "sale"
    result = choose(client, updated)[0]["result"]
    assert (result["price_before"], result["price"]) == (2800, 3300)
    assert products(client)["Milk"]["price"] == 3300
    activity = client.get("/api/dashboard").json()["voice_activity"][0]
    assert (activity["kind"], activity["price_before"], activity["price"]) == ("price_update", 2800, 3300)
    assert "transcript" not in activity
    assert any(item["name"] == "Milk" and item["type"] == "sale" and item["amount"] == 5600
               for item in client.get("/api/ledger").json()["items"])


def test_price_confirmation_requires_current_catalog_price_and_can_be_reversed(client):
    milk = products(client)["Milk"]
    stale = prepare(client, "price_update", product_id=milk["id"], price=3600)
    other = prepare(client, "price_update", product_id=milk["id"], price=3500)
    confirmed = choose(client, other)[0]
    assert choose(client, stale, ok=False).status_code == 409
    assert products(client)["Milk"]["price"] == 3500
    choose(client, prepare(client, "undo", target=confirmed["id"]))
    assert products(client)["Milk"]["price"] == milk["price"]


def test_flagship_clarification_confirmation_and_reversal(client):
    original=snapshot(client)
    result=send(client,EXAMPLE)
    demand, credit, reminder=result["operations"]
    assert [o["kind"] for o in (demand,credit,reminder)]==["demand","credit","reminder"]
    assert demand["data"]["customers"]==10
    assert "quantity" not in demand["data"]
    assert demand["question"]=="Did each customer request one milk packet?"
    assert reminder["data"]["due"]==(business_day()+timedelta(days=1)).isoformat()
    assert choose(client,demand,credit,reminder,ok=False).status_code==409
    assert snapshot(client)==original
    clarified=send(client,"One each",session_id=result["id"])["operations"]
    assert clarified[0]["data"]["quantity"]==10
    assert clarified[0]["preview"]=={"estimated_revenue":30000,"estimated_profit":5000}
    assert snapshot(client)==original
    confirmed=choose(client,*clarified)
    assert confirmed[0]["result"]["estimated_revenue"]==30000
    assert confirmed[0]["result"]["estimated_profit"]==5000
    assert snapshot(client)["missed_revenue"]==30000
    assert snapshot(client)["credit"]==original["credit"]+50000
    assert snapshot(client)["sales"]==original["sales"]
    assert choose(client,*clarified)==confirmed
    assert choose(client,prepare(client,"undo",target=confirmed[0]["id"]))[0]["status"]=="confirmed"
    assert snapshot(client)["missed_revenue"]==original["missed_revenue"]
    audit=client.get("/api/ledger").json()["audit"]
    assert any(event["action"]=="reversal" and event["operation_id"]==confirmed[0]["id"] for event in audit)


def test_correction_cancellation_and_racing_confirmation(client):
    baseline=snapshot(client)
    result=send(client,"Ravi took fifteen or fifty rupees on credit.")
    draft=result["operations"][0]
    assert draft["data"]["uncertain"] and draft["missing"]==["amount"]
    fixed=send(client,"Change the amount to 150 rupees.",session_id=result["id"])["operations"][0]
    assert fixed["data"]["amount"]==15000 and not fixed["missing"]
    assert choose(client,draft,ok=False).status_code==409
    assert choose(client,fixed,action="cancel")[0]["status"]=="cancelled"
    assert snapshot(client)==baseline
    command=send(client,"Ravi took 150 rupees on credit.")["operations"][0]
    with ThreadPoolExecutor(max_workers=2) as executor:
        futures=[executor.submit(choose,client,command) for _ in range(2)]
        responses=[future.result() for future in futures]
    assert responses[0]==responses[1]
    assert snapshot(client)["credit"]==baseline["credit"]+15000


@pytest.mark.parametrize(("language","command"),[
    ("ta","இன்று பத்து பேர் பால் கேட்டார்கள், இருப்பு இல்லை."),
    ("hi","दस ग्राहकों ने दूध माँगा, स्टॉक खत्म।"),
    ("tanglish","Innaiku pathu peru paal kettanga, stock illa."),
    ("hinglish","Aaj das log doodh maang rahe the, stock khatam."),
    ("en","Ten customers asked for milk, out of stock."),
])
def test_regional_product_and_count_aliases(client, language, command):
    response=send(client,command,language=language)
    draft=response["operations"][0]
    assert draft["data"]["product_name"]=="Milk"
    assert draft["data"]["customers"]==10
    assert draft["missing"]==["quantity"]


def test_amount_validation_and_number_normalization(client):
    assert money("₹1,20,000.50")==12000050
    assert money("two thousand rupees")==200000
    assert money("five hundred and fifty rupees")==55000
    assert money("पाँच सौ रुपये")==50000
    assert money("minus one rupee") is None
    assert money("₹-500") is None
    assert money("₹5,00") is None
    assert money("₹2.001") is None
    response=send(client,"Ravi borrowed -500 rupees on credit.")
    assert response["operations"][0]["missing"]==["amount"]


def test_conversation_respects_counts_currency_and_questions(client):
    result=send(client,"Ravi owes 500 rupees and milk is out of stock.")
    credit,demand=result["operations"]
    assert credit["data"]["customer"]=="Ravi"
    assert credit["data"]["amount"]==50000
    assert demand["missing"]==["quantity"]
    assert "quantity" not in demand["data"]
    unknown=send(client,"Is 500 rupees on credit.")["operations"]
    assert not unknown
    followup=send(client,"Ravi paid back 120 rupees.",session_id=result["id"])["operations"]
    assert followup[0]["kind"]=="repayment"
    assert followup[0]["data"]["amount"]==12000
    assert send(client,"Would I make more if I sold five milk packets?")["operations"]==[]
    assert send(client,"Do I still have milk on the shelf?")["queries"][0]["text"]=="Milk has 4 saleable units."
    totals=snapshot(client)
    finished=send(client,"How much did I take in today?")["queries"][0]["text"]
    assert finished.startswith("Recorded sales · today · ₹") and totals["sales"]>0


def test_local_conversation_uses_shop_facts_and_previous_turns(client, monkeypatch):
    import json

    calls=[]

    def local_request(url, timeout, payload=None):
        if url.endswith("/api/tags"):
            return {"models":[{"name":"qwen3:4b"}]}
        calls.append(payload)
        return {"message":{"content":"Try smaller orders and rotate the oldest stock first."}}

    monkeypatch.setattr("app.conversation.local_request",local_request)
    assert client.get("/api/voice/capabilities").json()=={"conversation":True}
    before=snapshot(client)
    result=send(client,"What is a simple way to avoid wasting it?",source="speech",converse=True,history=[
        {"role":"user","text":"Let’s talk about milk in my shop today."},{"role":"assistant","text":"You have four saleable milk units."},
    ])
    assert result["mode"]=="local-conversation"
    assert result["reply"].startswith("Try smaller orders") and result["operations"]==[]
    assert calls[0]["messages"][1]["content"]=="Let’s talk about milk in my shop today."
    facts=json.loads(calls[0]["messages"][0]["content"].split("Current shop facts (JSON): ")[1])
    assert next(product for product in facts["products"] if product["name"]=="Milk")["saleable_units"]==4
    assert facts["today_paise"]["sales"]==before["sales"]
    assert snapshot(client)==before


def test_model_based_drafts_require_verbatim_evidence_and_confirmation(client, monkeypatch):
    import json

    def local_request(url, timeout, payload=None):
        if url.endswith("/api/tags"):
            return {"models":[{"name":"qwen3:4b"}]}
        return {"message":{"content":json.dumps({"reply":"A draft is ready.","actions":[
            {"kind":"sale","product":"milk","quantity_words":"three milk packs","evidence":"three milk packs went across the counter"},
            {"kind":"sale","product":"rice","quantity_words":"ten kilos","evidence":"we moved ten kilos of rice"},
        ]})}}

    monkeypatch.setattr("app.conversation.local_request",local_request)
    before=snapshot(client)
    result=send(client,"Three milk packs went across the counter.",converse=True)
    assert result["mode"]=="local-conversation"
    assert len(result["operations"])==1
    draft=result["operations"][0]
    assert draft["data"]["product_name"]=="Milk"
    assert draft["data"]["quantity"]==3
    assert snapshot(client)==before
    choose(client,draft)
    assert snapshot(client)["sales"]-before["sales"]==9000


def test_open_ended_reply_discards_fabricated_receipts_and_partial_sentences(client, monkeypatch):
    model_responses = iter([
        {"message":{"content":"I processed the order and sent it to your supplier."}},
        {"message":{"content":"Try smaller batches. If the milk is close to"}, "done_reason":"length"},
    ])

    def local_request(url, timeout, payload=None):
        if url.endswith("/api/tags"):
            return {"models":[{"name":"qwen3:4b"}]}
        return next(model_responses)

    monkeypatch.setattr("app.conversation.local_request", local_request)
    before = snapshot(client)
    question = "What is a simple way to avoid waste?"
    invalid = send(client, question, converse=True)
    assert "processed" not in invalid["reply"] and not invalid["operations"]
    assert send(client, question, converse=True)["reply"] == "Try smaller batches."
    assert snapshot(client) == before


def test_local_conversation_unavailable_has_a_helpful_reply(client, monkeypatch):
    def unavailable(*args, **kwargs):
        raise TimeoutError

    monkeypatch.setattr("app.conversation.local_request",unavailable)
    assert client.get("/api/voice/capabilities").json()=={"conversation":False}
    reply=send(client,"I’ve never used a shop tool before. Where do I start?",converse=True)
    assert "Tell me a little more." in reply["reply"] and reply["operations"]==[]


def test_unknown_and_unpriced_demand_never_fabricate_estimates(client):
    unknown=send(client,"Ten customers asked for oat milk, out of stock.")["operations"][0]
    assert unknown["data"]["product_name"]=="Oat Milk"
    assert "product_id" not in unknown["data"]
    unknown=patch(client,unknown,quantity=10)
    result=choose(client,unknown)[0]["result"]
    assert result["estimated_revenue"] is None and result["estimated_profit"] is None
    tofu=send(client,"Ten customers asked for tofu, out of stock.")["operations"][0]
    assert tofu["data"]["product_name"]=="Tofu"
    report=client.get("/api/demand?period=today").json()
    assert report["unpriced"]==10 and report["estimated_revenue"]==0


def test_substitution_revenue_capacity_and_reversal(client):
    original=products(client)
    baseline=snapshot(client)
    demand=choose(client,prepare(client,"demand",product_id=original["Milk"]["id"],quantity=10))[0]
    demand_id=demand["result"]["demand_id"]
    alternatives=client.get(f"/api/demand/{demand_id}/alternatives").json()
    assert [option["name"] for option in alternatives]==["Toned Milk"]
    candidate=alternatives[0]
    decline=prepare(client,"recovery",product_id=candidate["id"],demand_id=demand_id,quantity=2,accepted=False)
    choose(client,decline)
    assert snapshot(client)["missed_revenue"]==30000 and snapshot(client)["sales"]==baseline["sales"]
    assert choose(client,prepare(client,"recovery",product_id=candidate["id"],demand_id=demand_id,quantity=11,accepted=True),ok=False).status_code==409
    accept=choose(client,prepare(client,"recovery",product_id=candidate["id"],demand_id=demand_id,quantity=2,accepted=True))[0]
    changed=snapshot(client)
    assert changed["missed_revenue"]==24000 and changed["sales"]==baseline["sales"]+5600
    assert products(client)["Toned Milk"]["stock"]==original["Toned Milk"]["stock"]-2
    blocked=prepare(client,"undo",target=demand["id"])
    assert choose(client,blocked,ok=False).status_code==409
    choose(client,prepare(client,"undo",target=accept["id"]))
    assert snapshot(client)["sales"]==baseline["sales"]
    assert snapshot(client)["missed_revenue"]==30000


def test_expiry_stock_and_atomic_rollback(client):
    inventory=client.get("/api/inventory").json()
    assert any(batch["state"]=="expired" and batch["product"]=="Bread" for batch in inventory["expiry"])
    assert any(batch["state"]=="damaged" and batch["product"]=="Eggs" for batch in inventory["expiry"])
    baseline=snapshot(client)
    eggs=products(client)["Eggs"]
    bread=products(client)["Bread"]
    good=prepare(client,"sale",product_id=eggs["id"],quantity=1)
    too_much=prepare(client,"sale",product_id=bread["id"],quantity=bread["stock"]+1)
    assert choose(client,good,too_much,ok=False).status_code==409
    assert snapshot(client)==baseline and products(client)["Eggs"]["stock"]==eggs["stock"]
    milk=products(client)["Milk"]
    invalid=prepare(client,"inventory",product_id=milk["id"],quantity=10,expires=str(business_day()-timedelta(days=1)))
    assert choose(client,invalid,ok=False).status_code==409


def test_damaged_units_are_unsaleable_and_writeoff_is_reversible(client):
    milk=products(client)["Milk"]
    inventory=client.get("/api/inventory").json()
    batch=next(b for b in inventory["batches"] if b["product_id"]==milk["id"])
    invalid=prepare(client,"waste",product_id=milk["id"],batch_id=batch["id"],quantity=2,waste_state="expired")
    assert choose(client,invalid,ok=False).status_code==409
    writeoff=prepare(client,"waste",product_id=milk["id"],batch_id=batch["id"],quantity=2,waste_state="damaged")
    assert products(client)["Milk"]["stock"]==milk["stock"]
    recorded=choose(client,writeoff)[0]
    assert recorded["result"]["value"]==5000
    assert products(client)["Milk"]["stock"]==milk["stock"]-2
    assert choose(client,prepare(client,"sale",product_id=milk["id"],quantity=3),ok=False).status_code==409
    choose(client,prepare(client,"undo",target=recorded["id"]))
    assert products(client)["Milk"]["stock"]==milk["stock"]


def test_expired_alternatives_are_filtered(client, tmp_path):
    import sqlite3

    products_by_name=products(client)
    milk=products_by_name["Milk"]
    toned=products_by_name["Toned Milk"]
    with sqlite3.connect(tmp_path / "shop.db") as connection:
        connection.execute("UPDATE batches SET expires=? WHERE product_id=?",
                           ((business_day()-timedelta(days=1)).isoformat(),toned["id"]))
    demand=choose(client,prepare(client,"demand",product_id=milk["id"],quantity=2))[0]
    demand_id=demand["result"]["demand_id"]
    assert client.get(f"/api/demand/{demand_id}/alternatives").json()==[]
    expired=prepare(client,"recovery",product_id=toned["id"],demand_id=demand_id,quantity=1,accepted=True)
    assert choose(client,expired,ok=False).status_code==409


def test_credit_sale_and_repayment_never_double_count_revenue(client):
    original=snapshot(client)
    milk=products(client)["Milk"]
    choose(client,prepare(client,"credit",customer="Kavitha",product_id=milk["id"],quantity=1,amount=3000))
    assert snapshot(client)["sales"]==original["sales"]+3000
    choose(client,prepare(client,"repayment",customer="Kavitha",amount=3000))
    assert snapshot(client)["sales"]==original["sales"]+3000
    assert snapshot(client)["credit"]==original["credit"]
    assert choose(client,prepare(client,"repayment",customer="Kavitha",amount=10000000),ok=False).status_code==409


def test_budget_forecast_and_simulation_are_bounded_and_read_only(client):
    before=snapshot(client)
    milk=products(client)["Milk"]
    for budget in [1,2500,200000,99999999]:
        result=client.get("/api/planner",params={"budget":budget}).json()
        assert result["spent"]+result["remaining"]==budget
        assert result["spent"]==sum(item["spend"] for item in result["items"])
        assert all(item["recommended_units"]<=item["quantity"] for item in result["items"])
    plan=client.get("/api/planner",params={"budget":200000,"product":milk["id"],"quantity":3}).json()
    assert next(item["recommended_units"] for item in plan["items"] if item["id"]==milk["id"])<=3
    narrative=send(client,"I have 2,000 rupees. What should I buy?")
    assert narrative["queries"][0]["budget"]==200000 and not narrative["warnings"]
    capped=send(client,"Purchase plan, cap milk at 3 packets with 2000 rupees.")["queries"][0]
    assert capped["quantity"]==3 and capped["product_id"]==milk["id"]
    sim=client.post("/api/simulator",json={"product_id":milk["id"],"additional_units":10,"budget":10000}).json()
    assert sim["purchased"]==4 and sim["purchase_cost"]==10000
    assert snapshot(client)==before


def test_preferences_aliases_scoped_sessions_and_demo_reset(client):
    cookie=client.cookies.get("kadai_shop")
    profile=client.get("/api/session").json()
    assert profile["demo"]
    assert client.patch("/api/session/preferences",json={"language":"hi","theme":"dark","quick_voice":True}).json()["language"]=="hi"
    assert client.get("/api/briefing").json()["text"].startswith("दर्ज बिक्री")
    milk=products(client)["Milk"]
    assert client.post(f"/api/inventory/products/{milk['id']}/aliases",json={"alias":"morning sachet"}).status_code==201
    draft=send(client,"1 morning sachet is out of stock.")["operations"][0]
    assert draft["data"]["product_id"]==milk["id"]
    choose(client,draft)
    assert snapshot(client)["missed_revenue"]==3000
    assert client.post("/api/session/reset-demo").status_code==200
    assert client.cookies.get("kadai_shop")==cookie and snapshot(client)["missed_revenue"]==0
    assert client.get("/api/ledger").json()["audit"]==[]
    assert client.get("/api/session").json()["theme"]=="dark"
    assert client.get("/api/voice/pending",headers={"X-Kadai-Queue-Scope":"wrong"}).status_code==401
    onboard=client.post("/api/session/onboard",json={"name":"New shop","kind":"kirana","language":"en","demo":False}).json()
    assert not onboard["demo"] and onboard["queue_scope"]!=profile["queue_scope"]
    assert products(client)=={}
    assert choose(client,draft,ok=False).status_code==409
    assert client.post("/api/session/reset-demo").status_code==409


def test_voice_privacy_clear_preserves_confirmed_records(client):
    confirmed=send(client,"Two milk packets are out of stock.")["operations"][0]
    choose(client,confirmed)
    send(client,"Ravi took 250 rupees on credit.")
    assert len(client.get("/api/voice/pending").json())==1
    assert client.delete("/api/session/voice-data").status_code==200
    assert not client.get("/api/voice/pending").json()
    assert snapshot(client)["missed_revenue"]==6000
    assert all(not e["transcript"] for e in client.get("/api/ledger").json()["audit"])


def test_idempotency_partitions_and_restart(tmp_path):
    url=f"sqlite:///{tmp_path / 'restart.db'}"
    request_id=str(uuid4())
    with TestClient(create_app(url)) as client:
        client.post("/api/session/demo")
        first=send(client,"Two milk packets are out of stock.",request_id=request_id)
        assert first==send(client,"Two milk packets are out of stock.",request_id=request_id)
        choose(client,*first["operations"])
        cookie=client.cookies.get("kadai_shop")
    with TestClient(create_app(url)) as restarted:
        restarted.cookies.set("kadai_shop",cookie)
        assert snapshot(restarted)["missed_revenue"]==6000
        assert restarted.post("/api/session/demo").status_code==200
        assert snapshot(restarted)["missed_revenue"]==6000
        restarted.cookies.clear()
        restarted.post("/api/session/demo")
        assert snapshot(restarted)["missed_revenue"]==0
        assert choose(restarted,*first["operations"],ok=False).status_code==409


def test_supplier_cost_and_openapi(client):
    rice=next(item for item in client.get("/api/suppliers").json() if item["product"]=="Rice" and item["supplier"]=="Kaveri Wholesale")
    assert (rice["previous"],rice["current"],rice["change"],rice["pct"])==(4500,5000,500,11.1)
    schema=client.get("/api/openapi.json").json()
    assert schema["info"]["title"]=="KadaiMind AI"
    assert "post" in schema["paths"]["/api/voice/confirm"]
    assert client.get("/api/health").headers["Cache-Control"]=="no-store"


def test_optional_provider_has_consent_validation_and_local_fallback(tmp_path, monkeypatch):
    monkeypatch.setenv("KADAI_AI_BASE_URL","https://example.test/v1")
    monkeypatch.setenv("KADAI_AI_MODEL","test-provider")
    exchanges=[]

    def reply(endpoint, headers, payload):
        exchanges.append((endpoint,payload["messages"][-1]["content"]))
        return {"choices":[{"message":{"content":'{"intent":"briefing"}'}}]}

    monkeypatch.setattr("app.providers.exchange",reply)
    with TestClient(create_app(f"sqlite:///{tmp_path / 'provider.db'}")) as client:
        assert client.post("/api/session/demo").json()["enhanced_ai"]
        assert send(client,"What is happening around the counter today?")["mode"]=="deterministic"
        assert send(client,"What is happening around the counter today?",source="speech",allow_external_ai=True)["mode"]=="deterministic"
        assert not exchanges
        before=snapshot(client)
        answer=send(client,"What is happening around the counter today?",allow_external_ai=True)
        assert answer["mode"]=="enhanced-read-only" and answer["queries"][0]["type"]=="briefing"
        assert exchanges==[("https://example.test/v1/chat/completions","What is happening around the counter today?")]
        def unavailable(*_args):
            raise TimeoutError

        monkeypatch.setattr("app.providers.exchange",unavailable)
        assert send(client,"What is happening around the counter today?",allow_external_ai=True)["mode"]=="deterministic"
        pending=send(client,EXAMPLE,allow_external_ai=True)
        assert pending["mode"]=="deterministic" and len(pending["operations"])==3
        assert snapshot(client)==before

        def invalid(*_args):
            return {"choices":[{"message":{"content":'{"intent":"sale","amount":500}'}}]}

        monkeypatch.setattr("app.providers.exchange",invalid)
        result=send(client,"What is happening around the counter today?",allow_external_ai=True)
        assert not result["operations"] and not result["queries"] and result["mode"]=="deterministic"
