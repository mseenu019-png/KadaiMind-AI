import os
from contextlib import asynccontextmanager
from hashlib import sha256

from fastapi import Depends, FastAPI, HTTPException, Query, Request, Response
from fastapi.responses import JSONResponse, RedirectResponse
from sqlalchemy import delete, select, text
from sqlalchemy.exc import IntegrityError

from .analytics import Snapshot
from .conversation import basic_reply, configured_conversation, conversation_facts, evidence_values
from .catalog import clear_demo, create_shop
from .database import Base, DATABASE_URL, make_engine, session_factory, transaction
from .models import Audit, Demand, Operation, Preference, Product, ProductAlias, Shop, VoiceSession
from .operations import BusinessError, apply, audit, owned, require
from .parser import normalized
from .providers import configured_provider
from .schemas import (AddAlias, AddProduct, Confirm, Draft, Interpret, Onboarding, Patch, Preferences,
                      Prepare, Selection, Simulation)
from .voice import adjust, answer, catalog_words, create_op, create_session, find_session, interpret_request, operations, view
from .shop_voice import invented_receipt, observation, workflow_guard

COOKIE = "kadai_shop"
PERIOD = "^(today|week|month)$"


def create_app(database_url=DATABASE_URL):
    engine = make_engine(database_url)
    factory = session_factory(engine)
    provider = configured_provider()
    local_ai = configured_conversation()

    @asynccontextmanager
    async def lifespan(_app):
        Base.metadata.create_all(engine)
        if engine.dialect.name == "sqlite":
            with engine.connect() as conn:
                conn.exec_driver_sql("PRAGMA journal_mode=WAL")
        yield
        engine.dispose()

    app = FastAPI(title="KadaiMind AI", version="1.0.0", lifespan=lifespan,
                  docs_url=None, openapi_url="/api/openapi.json", redoc_url=None)

    @app.middleware("http")
    async def private_api(request: Request, call_next):
        response = await call_next(request)
        if request.url.path.startswith("/api/"):
            response.headers["Cache-Control"] = "no-store"
        return response

    @app.exception_handler(BusinessError)
    async def business_error(_request, error):
        return JSONResponse(status_code=409, content={"detail":str(error)})

    @app.exception_handler(IntegrityError)
    async def integrity_error(_request, _error):
        return JSONResponse(status_code=409, content={"detail":"That record already exists or is linked to another action."})

    def database():
        with factory() as db:
            yield db

    def assign_cookie(response, shop_id):
        response.set_cookie(COOKIE, shop_id, httponly=True, samesite="strict", max_age=31536000,
                            secure=os.getenv("COOKIE_SECURE") == "1", path="/")

    def active_shop(request: Request, db=Depends(database)):
        shop_id = request.cookies.get(COOKIE, "")
        shop = db.get(Shop, shop_id) if len(shop_id) == 36 else None
        if not shop:
            raise HTTPException(status_code=401, detail="Open the demo or set up a shop to continue.")
        scope = request.headers.get("X-Kadai-Queue-Scope")
        if scope is not None and scope != queue_scope(shop.id):
            raise HTTPException(status_code=401, detail="Open the original shop to sync this action.")
        # Release the read snapshot before any handler begins a write transaction.
        db.expunge(shop)
        db.rollback()
        return shop

    def queue_scope(shop_id):
        return sha256(shop_id.encode()).hexdigest()[:32]

    def shop_view(db, shop):
        pref = db.get(Preference, shop.id)
        return {"name":shop.name, "kind":shop.kind, "demo":shop.demo, "language":pref.language,
                "theme":pref.theme, "quick_voice":pref.quick_voice, "queue_scope":queue_scope(shop.id),
                "enhanced_ai":provider is not None}

    def op_for(db, shop_id, op_id):
        op = db.scalar(select(Operation).join(VoiceSession).where(Operation.id == str(op_id), VoiceSession.shop_id == shop_id))
        require(op, "This operation is unavailable for this shop.")
        return op, db.get(VoiceSession, op.session_id)

    @app.get("/api/health")
    def health(db=Depends(database)):
        db.execute(text("SELECT 1"))
        return {"status":"ok"}

    @app.get("/api/docs", include_in_schema=False)
    def docs():
        return RedirectResponse("/api-docs.html")

    @app.post("/api/session/demo")
    def demo(request: Request, response: Response, db=Depends(database)):
        cookie = request.cookies.get(COOKIE, "")
        with transaction(db, cookie if len(cookie)==36 else None):
            shop = db.get(Shop, cookie) if len(cookie) == 36 else None
            if not shop or not shop.demo:
                shop = create_shop(db)
        assign_cookie(response, shop.id)
        return shop_view(db, shop)

    @app.post("/api/session/onboard")
    def onboarding(payload: Onboarding, response: Response, db=Depends(database)):
        with transaction(db):
            shop = create_shop(db, payload.demo, payload.name, payload.kind, payload.language)
        assign_cookie(response, shop.id)
        return shop_view(db, shop)

    @app.get("/api/session")
    def session(shop=Depends(active_shop), db=Depends(database)):
        return shop_view(db, shop)

    @app.patch("/api/session/preferences")
    def preferences(payload: Preferences, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            pref = db.get(Preference, shop.id)
            for key, value in payload.model_dump(exclude_none=True).items():
                setattr(pref, key, value)
        return shop_view(db, shop)

    @app.post("/api/session/reset-demo")
    def reset_demo(shop=Depends(active_shop), db=Depends(database)):
        require(shop.demo, "Reset is available only for a demo shop.")
        with transaction(db, shop.id):
            clear_demo(db, shop.id)
        return {"status":"reset"}

    @app.delete("/api/session/voice-data")
    def clear_voice_data(shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            for entry in db.scalars(select(VoiceSession).where(VoiceSession.shop_id == shop.id)):
                entry.transcript = ""
                for op in db.scalars(select(Operation).where(Operation.session_id == entry.id, Operation.status == "pending")):
                    op.status = "cancelled"
                    op.version += 1
            for event in db.scalars(select(Audit).where(Audit.shop_id == shop.id)):
                event.transcript = ""
        return {"status":"cleared"}

    @app.get("/api/dashboard")
    def dashboard(period: str = Query("today", pattern=PERIOD), shop=Depends(active_shop), db=Depends(database)):
        recent = db.execute(select(Audit, Operation, VoiceSession).join(Operation, Audit.operation_id == Operation.id)
                            .join(VoiceSession, Operation.session_id == VoiceSession.id).where(
            Audit.shop_id == shop.id, Audit.action == "confirm", Operation.status == "confirmed",
            VoiceSession.source.in_(("speech", "typed"))).order_by(Audit.id.desc()).limit(4))
        activity = [{"id":event.id,"kind":op.kind,"source":session.source,"at":event.created_at.isoformat()+"Z",
                     "product":op.result.get("product"),"price":op.result.get("price"),
                     "price_before":op.result.get("price_before"),"quantity":op.result.get("quantity")}
                    for event, op, session in recent]
        return Snapshot(db, shop.id).dashboard(period) | {"voice_activity":activity}

    @app.get("/api/demand")
    def demand(period: str = Query("month", pattern=PERIOD), shop=Depends(active_shop), db=Depends(database)):
        snapshot = Snapshot(db, shop.id)
        return snapshot.demand(period) | {"trend":snapshot.dashboard(period)["trend"]}

    @app.get("/api/demand/{demand_id}/alternatives")
    def alternatives(demand_id: int, shop=Depends(active_shop), db=Depends(database)):
        original = owned(db, Demand, shop.id, demand_id)
        require(not original.reversed, "This opportunity has been reversed.")
        return Snapshot(db, shop.id).alternatives(original)

    @app.get("/api/inventory")
    def inventory(shop=Depends(active_shop), db=Depends(database)):
        return Snapshot(db, shop.id).inventory()

    @app.post("/api/inventory/products", status_code=201)
    def add_product(payload: AddProduct, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            products = db.scalars(select(Product).where(Product.shop_id == shop.id))
            require(all(normalized(p.name)!=normalized(payload.name) for p in products), "That product name already exists.")
            values = payload.model_dump()
            require(len(values["category"])<=40 and len(values["brand"])<=40, "Category and brand can contain up to 40 characters.")
            product = Product(shop_id=shop.id, **values)
            db.add(product)
            db.flush()
            return {"id":product.id, "name":product.name}

    @app.post("/api/inventory/products/{product_id}/aliases", status_code=201)
    def alias(product_id: int, payload: AddAlias, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            product = owned(db, Product, shop.id, product_id)
            word = normalized(payload.alias)
            require(all(normalized(p.name)!=word for p in db.scalars(select(Product).where(Product.shop_id == shop.id))),
                    "This alias already matches a catalog product.")
            db.add(ProductAlias(shop_id=shop.id, product_id=product.id, alias=word))
        return {"product":product.name, "alias":word}

    @app.get("/api/ledger")
    def ledger(period: str = Query("month", pattern=PERIOD), shop=Depends(active_shop), db=Depends(database)):
        events = list(db.scalars(select(Audit).where(Audit.shop_id == shop.id).order_by(Audit.id.desc()).limit(100)))
        return {"items":Snapshot(db, shop.id).ledger(period)[:400], "audit":[
            {"id":e.id,"operation_id":e.operation_id,"action":e.action,"transcript":e.transcript,
             "details":e.details,"timestamp":e.created_at.isoformat()+"Z"} for e in events]}

    @app.get("/api/credit")
    def credit(shop=Depends(active_shop), db=Depends(database)):
        pref = db.get(Preference, shop.id)
        accounts = Snapshot(db, shop.id).accounts()
        templates = {"en":"Hello {name}, a quick reminder from {shop}. Your outstanding balance is {amount}. Please let us know when convenient. Thank you.",
                     "ta":"வணக்கம் {name}. {shop} கடையில் உங்களின் நிலுவை {amount}. வசதியான நேரத்தில் செலுத்துங்கள். நன்றி.",
                     "hi":"नमस्ते {name}। {shop} में आपका बकाया {amount} है। सुविधा के अनुसार भुगतान करें। धन्यवाद।"}
        lang = {"tanglish":"ta", "hinglish":"hi"}.get(pref.language, pref.language)
        for account in accounts:
            account["draft"] = templates[lang].format(name=account["name"], shop=shop.name, amount=f"₹{account['balance']/100:,.2f}")
        return accounts

    @app.get("/api/suppliers")
    def suppliers(shop=Depends(active_shop), db=Depends(database)):
        return Snapshot(db, shop.id).supplier_prices()

    @app.get("/api/forecast")
    def forecast(shop=Depends(active_shop), db=Depends(database)):
        return Snapshot(db, shop.id).forecast()

    @app.get("/api/planner")
    def planner(budget: int = Query(200000, ge=1, le=100000000), product: int | None = Query(None, gt=0),
                quantity: int | None = Query(None, ge=0, le=10000), shop=Depends(active_shop), db=Depends(database)):
        snapshot = Snapshot(db, shop.id)
        if product is not None:
            require(product in snapshot.products, "That product is unavailable for this shop.")
        require((product is None) == (quantity is None), "Provide both a product and quantity cap.")
        return snapshot.plan(budget, product, quantity) | {"reminders":snapshot.reminders()}

    @app.get("/api/insights")
    def insights(shop=Depends(active_shop), db=Depends(database)):
        return Snapshot(db, shop.id).insights()

    @app.get("/api/briefing")
    def briefing(shop=Depends(active_shop), db=Depends(database)):
        return answer(Snapshot(db, shop.id), {"type":"briefing"}, db.get(Preference, shop.id).language)

    @app.post("/api/simulator")
    def simulator(payload: Simulation, shop=Depends(active_shop), db=Depends(database)):
        try:
            return Snapshot(db, shop.id).simulate(payload)
        except ValueError as exc:
            raise BusinessError(str(exc)) from exc

    @app.get("/api/voice/capabilities")
    def voice_capabilities(_shop=Depends(active_shop)):
        return {"conversation": bool(local_ai and local_ai.ready())}

    @app.post("/api/voice/interpret")
    def interpret(payload: Interpret, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            first_request = db.get(VoiceSession, str(payload.request_id)) is None
            result = interpret_request(db, shop.id, payload)
        unanswered = not result["operations"] and not result["queries"]
        if unanswered and (guarded := workflow_guard(payload.transcript, payload.language)):
            result["reply"] = guarded
            return result
        model = None
        if local_ai and first_request and payload.converse and payload.source != "demo" and unanswered:
            model = local_ai.installed_model()
        if local_ai and model:
            aliases, _ = catalog_words(db, shop.id)
            facts = conversation_facts(db, shop.id, payload.transcript, aliases, payload.history)
            # Release the read transaction while the model runs.
            db.rollback()
            generated = local_ai.respond(model, payload, facts)
            if generated:
                aliases, customers = catalog_words(db, shop.id)
                suggested = [draft for item in generated.actions
                             if (draft := evidence_values(item, payload.transcript, aliases, customers, payload.uncertain))]
                db.rollback()
                if suggested:
                    with transaction(db, shop.id):
                        session = find_session(db, shop.id, payload.request_id)
                        if session and session.transcript == payload.transcript and not operations(db, session.id):
                            result["operations"] = [view(db, create_op(db, session, draft, index), payload.language)
                                                    for index, draft in enumerate(suggested)]
                result["mode"] = "local-conversation"
                if not generated.actions and not invented_receipt(generated.reply):
                    result["reply"] = generated.reply
                if result["operations"] or result.get("reply"):
                    result["warnings"] = []
                    return result
        if (provider and first_request and payload.allow_external_ai and payload.source == "typed"
                and not payload.session_id and unanswered):
            aliases, _ = catalog_words(db, shop.id)
            query = provider.suggest_query(payload.transcript, aliases)
            if query:
                result["queries"] = [answer(Snapshot(db, shop.id), query, payload.language)]
                result["warnings"] = []
                result["mode"] = "enhanced-read-only"
                return result
        if payload.converse and unanswered:
            result["reply"] = basic_reply(payload.transcript, payload.language, bool(model))
        return result

    @app.get("/api/voice/pending")
    def pending_voice(shop=Depends(active_shop), db=Depends(database)):
        pending = db.execute(select(Operation, VoiceSession).join(VoiceSession).where(
            VoiceSession.shop_id == shop.id, Operation.status == "pending", VoiceSession.source != "manual")
            .order_by(VoiceSession.created_at.desc(), Operation.position).limit(60)).all()
        return [view(db, op, session.language) for op, session in pending]

    @app.post("/api/voice/prepare")
    def prepare(payload: Prepare, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            session, created = create_session(db, shop.id, payload.request_id, "", payload.language, "manual")
            if created:
                op = create_op(db, session, payload.draft, 0)
            else:
                op = db.scalar(select(Operation).where(Operation.session_id == session.id).limit(1))
                require(op, "This request identifier belongs to another voice action.")
            return view(db, op, session.language)

    @app.patch("/api/voice/operations/{op_id}")
    def edit(op_id: str, payload: Patch, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            op, session = op_for(db, shop.id, op_id)
            require(op.version==payload.version, "This draft has changed. Review the latest details.")
            adjust(db, session, op, payload.model_dump(exclude={"version"}, exclude_none=True))
            return view(db, op, session.language)

    @app.post("/api/voice/confirm")
    def confirm(payload: Confirm, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            selected = [(*op_for(db, shop.id, entry.id), entry.version) for entry in payload.operations]
            for op, session, version in selected:
                if op.status == "confirmed" and op.version == version+1:
                    continue
                require(op.status=="pending" and op.version==version, "This action is no longer on the version you reviewed.")
                op.result = apply(db, shop.id, Draft.model_validate(op.data))
                op.status, op.version = "confirmed", op.version+1
                audit(db, shop.id, op, "confirm", {"kind":op.kind, "data":op.data, "result":op.result}, session.transcript)
                db.flush()
            product_ids = [op.data.get("product_id") or op.result.get("product_id") for op, _, _ in selected]
            product_id = next((item for item in reversed(product_ids) if item), None)
            product = db.get(Product, product_id) if product_id else None
            return {"operations":[view(db, op, session.language) for op, session, _ in selected],
                    "shop":observation(db, product)}

    @app.post("/api/voice/cancel")
    def cancel(payload: Confirm, shop=Depends(active_shop), db=Depends(database)):
        with transaction(db, shop.id):
            selected = [(*op_for(db, shop.id, entry.id), entry.version) for entry in payload.operations]
            for op, session, version in selected:
                if op.status == "cancelled" and op.version == version+1:
                    continue
                require(op.status=="pending" and op.version==version, "This action is no longer on the version you reviewed.")
                op.status, op.version = "cancelled", op.version+1
                audit(db, shop.id, op, "cancel", {"kind":op.kind}, session.transcript)
            return {"operations":[view(db, op, session.language) for op, session, _ in selected]}

    return app


app = create_app()
