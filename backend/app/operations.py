from datetime import date, timedelta

from sqlalchemy import select

from .analytics import Snapshot
from .database import business_day
from .models import (Audit, Batch, Credit, Customer, Demand, Operation, Product, Purchase,
                     Recommendation, Recovery, Reminder, Sale, SaleItem, Supplier, VoiceSession)
from .parser import normalized
from .schemas import Draft


class BusinessError(ValueError):
    pass


def require(condition, message):
    if not condition:
        raise BusinessError(message)


def owned(db, model, shop_id, identifier):
    record = db.get(model, identifier) if identifier is not None else None
    require(record and record.shop_id == shop_id, "That record is unavailable for this shop.")
    return record


def last_action(db, shop_id):
    return db.scalar(select(Operation).join(VoiceSession).where(
        VoiceSession.shop_id == shop_id, Operation.status == "confirmed", Operation.kind != "undo")
        .join(Audit, (Audit.operation_id == Operation.id) & (Audit.action == "confirm"))
        .order_by(Audit.id.desc()).limit(1))


def missing_fields(draft):
    fields = []
    if draft.kind == "demand":
        if not draft.product_name:
            fields.append("product_name")
        if draft.quantity is None:
            fields.append("quantity")
    elif draft.kind in {"sale", "inventory", "purchase", "reminder", "stock_update"}:
        if not draft.product_id:
            fields.append("product_name")
        if draft.kind == "stock_update":
            if draft.stock_target is None:
                fields.append("stock_target")
        elif draft.quantity is None:
            fields.append("quantity")
    if draft.kind == "price_update":
        if not draft.product_id:
            fields.append("product_name")
        if draft.price is None or draft.uncertain:
            fields.append("price")
    if draft.kind in {"credit", "repayment"}:
        if draft.customer_choices:
            fields.append("customer_id")
        elif not draft.customer:
            fields.append("customer")
        if draft.amount is None:
            fields.append("amount")
    if draft.kind == "purchase":
        if not draft.supplier:
            fields.append("supplier")
        if draft.cost is None:
            fields.append("cost")
    if draft.kind == "reminder" and draft.due is None:
        fields.append("due")
    if draft.kind == "recovery":
        for field in ("product_id", "demand_id", "quantity", "accepted"):
            if getattr(draft, field) is None:
                fields.append(field)
    if draft.kind == "waste":
        if draft.product_id is None:
            fields.append("product_name")
        for field in ("batch_id", "quantity", "waste_state"):
            if getattr(draft, field) is None:
                fields.append(field)
    if draft.kind == "undo" and not draft.target:
        fields.append("target")
    if draft.kind == "decision" and not draft.key:
        fields.append("key")
    if draft.uncertain:
        numeric = next((f for f in ("amount", "stock_target", "quantity") if getattr(draft, f) is not None), None)
        if numeric and numeric not in fields:
            fields.append(numeric)
    return fields


def active_batches(db, product):
    today = business_day()
    return list(db.scalars(select(Batch).where(
        Batch.product_id == product.id, Batch.reversed.is_(False), Batch.status == "active", Batch.quantity > 0,
        (Batch.expires.is_(None) | (Batch.expires >= today))).order_by(Batch.expires.is_(None), Batch.expires, Batch.id)))


def allocate(db, product, amount):
    batches = active_batches(db, product)
    require(sum(batch.quantity for batch in batches) >= amount, f"Only {sum(b.quantity for b in batches)} saleable units of {product.name} are available.")
    allocations = []
    for batch in batches:
        if not amount:
            break
        used = min(amount, batch.quantity)
        batch.quantity -= used
        amount -= used
        allocations.append({"batch_id": batch.id, "quantity": used, "cost": batch.cost})
    return allocations


def record_sale(db, shop_id, product, amount, source="retail"):
    require(product.price is not None, "Set a catalog selling price before recording a sale.")
    allocations = allocate(db, product, amount)
    cost = sum(a["quantity"] * a["cost"] for a in allocations) if all(a["cost"] is not None for a in allocations) else None
    sale = Sale(shop_id=shop_id, source=source)
    db.add(sale)
    db.flush()
    db.add(SaleItem(sale_id=sale.id, product_id=product.id, quantity=amount, price=product.price,
                    unit_cost=product.cost, total_cost=cost, allocations=allocations))
    return sale, amount * product.price, cost


def audit(db, shop_id, op, action, details, transcript=""):
    db.add(Audit(shop_id=shop_id, operation_id=op.id, action=action, transcript=transcript, details=details))


def new_batch(db, product, quantity, cost, expires):
    today = business_day()
    expires = expires or today + timedelta(days=product.shelf_days)
    require(expires >= today, "Enter a receiving expiry date of today or later.")
    batch = Batch(product_id=product.id, quantity=quantity, cost=cost, expires=expires)
    db.add(batch)
    db.flush()
    return batch


def credit_balance(db, shop_id, customer_id):
    entries = db.scalars(select(Credit).where(Credit.shop_id == shop_id, Credit.customer_id == customer_id, Credit.reversed.is_(False)))
    return sum(entry.amount if entry.kind == "credit" else -entry.amount for entry in entries)


def exact_customer(db, shop_id, draft):
    if draft.customer_id:
        return owned(db, Customer, shop_id, draft.customer_id)
    key = normalized(draft.customer)
    matches = [c for c in db.scalars(select(Customer).where(Customer.shop_id == shop_id))
               if normalized(c.name) == key or c.alias == key]
    require(len(matches) <= 1, "More than one customer matches. Select the correct account.")
    if matches:
        return matches[0]
    require(draft.kind == "credit", "This customer has no credit account to repay.")
    customer = Customer(shop_id=shop_id, name=draft.customer, alias=key)
    db.add(customer)
    db.flush()
    return customer


def prepare_values(db, shop_id, draft):
    if draft.product_id:
        product = owned(db, Product, shop_id, draft.product_id)
        draft.product_name = product.name
        if draft.kind == "price_update":
            draft.price_before = product.price
    if draft.customer_id:
        customer = owned(db, Customer, shop_id, draft.customer_id)
        draft.customer = customer.name
        draft.customer_choices = None
    elif draft.customer:
        matches = [c for c in db.scalars(select(Customer).where(Customer.shop_id == shop_id))
                   if normalized(c.name) == normalized(draft.customer) or c.alias == normalized(draft.customer)]
        draft.customer_choices = [{"id": c.id, "name": c.name} for c in matches] if len(matches) > 1 else None
        if len(matches) == 1:
            draft.customer_id = matches[0].id
    if draft.kind == "undo" and not draft.target:
        last = last_action(db, shop_id)
        if last:
            draft.target = last.id
    return draft


def apply(db, shop_id, draft):
    fields = missing_fields(draft)
    require(not fields, "Complete the required details before confirming.")
    product = owned(db, Product, shop_id, draft.product_id) if draft.product_id else None
    kind = draft.kind
    if kind == "demand":
        price = product.price if product else None
        cost = product.cost if product else None
        entry = Demand(shop_id=shop_id, product_id=draft.product_id, product_name=draft.product_name,
                       quantity=draft.quantity, customers=draft.customers, reason=draft.reason or "stockout",
                       price=price, cost=cost)
        db.add(entry)
        db.flush()
        return {"demand_id": entry.id, "quantity": entry.quantity, "product": entry.product_name,
                "estimated_revenue": price*draft.quantity if price is not None else None,
                "estimated_profit": (price-cost)*draft.quantity if price is not None and cost is not None else None}
    if kind == "sale":
        sale, revenue, cost = record_sale(db, shop_id, product, draft.quantity)
        return {"sale_id": sale.id, "quantity": draft.quantity, "product": product.name, "revenue": revenue,
                "profit": revenue-cost if cost is not None else None}
    if kind == "price_update":
        require(product.price == draft.price_before, "The selling price changed after this draft was prepared. Review the current price and save the draft again.")
        before = product.price
        product.price = draft.price
        return {"product": product.name, "product_id": product.id, "price_before": before, "price": draft.price}
    if kind in {"credit", "repayment"}:
        customer = exact_customer(db, shop_id, draft)
        sale = None
        if kind == "repayment":
            balance = credit_balance(db, shop_id, customer.id)
            require(draft.amount <= balance, "Repayment exceeds this customer's outstanding amount.")
        elif product:
            require(draft.quantity is not None, "Provide the product quantity for this credit sale.")
            sale, revenue, _ = record_sale(db, shop_id, product, draft.quantity, "credit")
            require(revenue == draft.amount, "Credit amount must match the catalog value of the sale.")
        entry = Credit(shop_id=shop_id, customer_id=customer.id, amount=draft.amount, kind=kind,
                       due=draft.due if kind == "credit" else None, sale_id=sale.id if sale else None)
        db.add(entry)
        db.flush()
        return {"credit_id": entry.id, "customer": customer.name, "amount": draft.amount,
                "balance": credit_balance(db, shop_id, customer.id), "sale_id": sale.id if sale else None}
    if kind == "inventory":
        batch = new_batch(db, product, draft.quantity, draft.cost or product.cost, draft.expires)
        return {"batch_id": batch.id, "quantity": draft.quantity, "product": product.name}
    if kind == "waste":
        origin = db.scalar(select(Batch).join(Product).where(
            Batch.id == draft.batch_id, Product.shop_id == shop_id, Batch.reversed.is_(False), Batch.status == "active"))
        require(origin and origin.quantity >= draft.quantity, "That batch or quantity is no longer available.")
        require(product and origin.product_id == product.id, "That batch does not belong to the selected product.")
        if draft.waste_state == "expired":
            require(origin.expires and origin.expires < business_day(), "Only a batch past its expiry date can be marked expired.")
        origin.quantity -= draft.quantity
        writeoff = Batch(product_id=origin.product_id, quantity=draft.quantity, cost=origin.cost,
                         purchased=origin.purchased, expires=origin.expires, status=draft.waste_state)
        db.add(writeoff)
        db.flush()
        return {"batch_id":writeoff.id, "quantity":draft.quantity, "status":draft.waste_state,
                "value":origin.cost*draft.quantity if origin.cost is not None else None,
                "allocations":[{"batch_id":origin.id,"quantity":draft.quantity}]}
    if kind == "stock_update":
        before = sum(b.quantity for b in active_batches(db, product))
        difference = draft.stock_target-before
        batch = new_batch(db, product, difference, product.cost, draft.expires) if difference > 0 else None
        allocations = allocate(db, product, -difference) if difference < 0 else []
        return {"batch_id": batch.id if batch else None, "allocations": allocations, "product": product.name,
                "quantity": draft.stock_target, "previous_quantity": before,
                "added_quantity": max(0, difference)}
    if kind == "purchase":
        supplier = next((s for s in db.scalars(select(Supplier).where(Supplier.shop_id == shop_id))
                         if normalized(s.name) == normalized(draft.supplier)), None)
        if not supplier:
            supplier = Supplier(shop_id=shop_id, name=draft.supplier)
            db.add(supplier)
            db.flush()
        batch = new_batch(db, product, draft.quantity, draft.cost, draft.expires)
        purchase = Purchase(shop_id=shop_id, supplier_id=supplier.id, product_id=product.id,
                            batch_id=batch.id, cost=draft.cost, quantity=draft.quantity)
        db.add(purchase)
        db.flush()
        return {"purchase_id": purchase.id, "batch_id": batch.id, "product": product.name,
                "quantity": draft.quantity, "spend": draft.quantity*draft.cost}
    if kind == "reminder":
        require(draft.due >= business_day(), "Use a reminder date of today or later.")
        reminder = Reminder(shop_id=shop_id, product_id=product.id, quantity=draft.quantity, due=draft.due)
        db.add(reminder)
        db.flush()
        return {"reminder_id": reminder.id, "quantity": draft.quantity, "product": product.name, "due": draft.due.isoformat()}
    if kind == "recovery":
        demand = owned(db, Demand, shop_id, draft.demand_id)
        require(not demand.reversed, "This opportunity has been reversed.")
        snapshot = Snapshot(db, shop_id)
        alternative = next((a for a in snapshot.alternatives(demand) if a["id"] == draft.product_id), None)
        require(alternative and draft.quantity <= alternative["max_quantity"], "The alternative or quantity is no longer available.")
        sale, revenue, _ = record_sale(db, shop_id, product, draft.quantity, "recovery") if draft.accepted else (None, 0, None)
        recovery = Recovery(demand_id=demand.id, product_id=product.id, quantity=draft.quantity,
                            sale_id=sale.id if sale else None, accepted=draft.accepted)
        db.add(recovery)
        db.flush()
        return {"recovery_id": recovery.id, "demand_id": demand.id, "sale_id": recovery.sale_id,
                "product": product.name, "quantity": draft.quantity, "accepted": draft.accepted, "revenue": revenue}
    if kind == "decision":
        require(draft.state, "Choose an action for the recommendation.")
        require(any(r["key"] == draft.key for r in Snapshot(db, shop_id).insights()), "That recommendation is no longer available.")
        current = db.scalar(select(Recommendation).where(Recommendation.shop_id == shop_id, Recommendation.key == draft.key))
        previous = current.state if current else "open"
        if current:
            current.state = draft.state
        else:
            db.add(Recommendation(shop_id=shop_id, key=draft.key, state=draft.state))
        return {"key": draft.key, "state": draft.state, "previous": previous}
    if kind == "undo":
        return reverse(db, shop_id, str(draft.target))
    raise BusinessError("Unsupported action.")


def restore_batches(db, allocations):
    for allocation in allocations:
        batch = db.get(Batch, allocation["batch_id"])
        require(batch and not batch.reversed and batch.status == "active", "An affected stock batch is unavailable.")
        batch.quantity += allocation["quantity"]


def reverse(db, shop_id, target):
    op = db.scalar(select(Operation).join(VoiceSession).where(Operation.id == target, VoiceSession.shop_id == shop_id))
    require(op and op.status == "confirmed" and op.kind != "undo", "This action cannot be reversed.")
    result = op.result
    if result.get("recovery_id"):
        db.get(Recovery, result["recovery_id"]).reversed = True
    if op.kind == "demand":
        dependents = db.scalars(select(Recovery).where(Recovery.demand_id == result["demand_id"], Recovery.reversed.is_(False))).first()
        require(not dependents, "Reverse the linked recovery before reversing this demand.")
        owned(db, Demand, shop_id, result["demand_id"]).reversed = True
    if result.get("credit_id"):
        entry = owned(db, Credit, shop_id, result["credit_id"])
        if entry.kind == "credit":
            require(credit_balance(db, shop_id, entry.customer_id) >= entry.amount,
                    "Reverse the linked repayment before reversing this credit.")
        entry.reversed = True
    if result.get("sale_id"):
        sale = owned(db, Sale, shop_id, result["sale_id"])
        for item in db.scalars(select(SaleItem).where(SaleItem.sale_id == sale.id)):
            restore_batches(db, item.allocations)
        sale.reversed = True
    if result.get("batch_id"):
        batch = db.get(Batch, result["batch_id"])
        require(batch.quantity == result.get("added_quantity", result["quantity"]),
                "Some units have since been used. Reverse the dependent stock movement first.")
        batch.reversed = True
    if result.get("allocations"):
        restore_batches(db, result["allocations"])
    if result.get("purchase_id"):
        owned(db, Purchase, shop_id, result["purchase_id"]).reversed = True
    if result.get("reminder_id"):
        owned(db, Reminder, shop_id, result["reminder_id"]).reversed = True
    if op.kind == "price_update":
        product = owned(db, Product, shop_id, result["product_id"])
        latest = db.scalar(select(Operation.id).join(VoiceSession).join(
            Audit, (Audit.operation_id == Operation.id) & (Audit.action == "confirm")).where(
            VoiceSession.shop_id == shop_id, Operation.kind == "price_update", Operation.status == "confirmed",
            Operation.data["product_id"].as_integer() == product.id).order_by(Audit.id.desc()).limit(1))
        require(latest == op.id and product.price == result["price"], "Reverse the newest price change for this product first.")
        product.price = result["price_before"]
    if op.kind == "decision":
        record = db.scalar(select(Recommendation).where(Recommendation.shop_id == shop_id, Recommendation.key == result["key"]))
        require(record and record.state == result["state"], "This recommendation has since changed.")
        record.state = result["previous"]
    op.status = "reversed"
    op.version += 1
    audit(db, shop_id, op, "reversal", {"original": op.kind})
    return {"reversed_operation": op.id, "kind": op.kind, "product_id": op.data.get("product_id")}
