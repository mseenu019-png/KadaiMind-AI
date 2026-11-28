from collections import defaultdict
from datetime import timedelta
from math import ceil, floor

from sqlalchemy import select

from .database import business_day
from .models import (Audit, Batch, Credit, Customer, Demand, Product, Purchase, Recommendation, Recovery,
                     Reminder, Sale, SaleItem, Supplier)

DAYS = {"today": 1, "week": 7, "month": 30}
NEAR_EXPIRY = 3


def row(obj, fields):
    return {field: getattr(obj, field) for field in fields.split()}


class Snapshot:
    def __init__(self, db, shop_id):
        self.db, self.shop_id, self.today = db, shop_id, business_day()
        self.products = {p.id: p for p in self.rows(Product)}
        self.batches = list(db.scalars(select(Batch).join(Product).where(Product.shop_id == shop_id, Batch.reversed.is_(False))))
        self.stock = defaultdict(int)
        self.usable_batches = defaultdict(list)
        for batch in self.batches:
            if batch.status == "active" and (batch.expires is None or batch.expires >= self.today):
                self.stock[batch.product_id] += batch.quantity
                self.usable_batches[batch.product_id].append(batch)
        self.sales = list(db.execute(select(Sale, SaleItem).join(SaleItem).where(
            Sale.shop_id == shop_id, Sale.reversed.is_(False))))
        self.demands = self.rows(Demand, Demand.reversed.is_(False))
        self.recoveries = list(db.scalars(select(Recovery).join(Demand).where(
            Demand.shop_id == shop_id, Demand.reversed.is_(False), Recovery.reversed.is_(False))))
        self.recovered = defaultdict(int)
        for recovery in self.recoveries:
            if recovery.accepted:
                self.recovered[recovery.demand_id] += recovery.quantity
        self.customers = {c.id: c for c in self.rows(Customer)}
        self.credits = self.rows(Credit, Credit.reversed.is_(False))
        self.suppliers = {s.id: s for s in self.rows(Supplier)}
        self.purchases = self.rows(Purchase, Purchase.reversed.is_(False))

    def rows(self, model, *conditions):
        return list(self.db.scalars(select(model).where(model.shop_id == self.shop_id, *conditions)))

    def demand_row(self, item):
        recovered = self.recovered[item.id]
        outstanding = max(0, item.quantity - recovered)
        return row(item, "id product_id product_name quantity customers reason price cost day") | {
            "outstanding": outstanding, "recovered": recovered,
            "estimated_revenue": item.price * outstanding if item.price is not None else None,
            "estimated_profit": (item.price - item.cost) * outstanding if item.price is not None and item.cost is not None else None,
            "category": self.products[item.product_id].category if item.product_id else "Uncatalogued",
        }

    def demand(self, period):
        start = self.today - timedelta(days=DAYS[period] - 1)
        entries = sorted((self.demand_row(d) for d in self.demands if start <= d.day <= self.today),
                         key=lambda d: (d["day"], d["id"]), reverse=True)
        by_category, by_reason, by_product = defaultdict(int), defaultdict(int), defaultdict(int)
        for entry in entries:
            by_category[entry["category"]] += entry["outstanding"]
            by_reason[entry["reason"]] += entry["quantity"]
            by_product[entry["product_name"]] += entry["outstanding"]
        return {"items": entries, "quantity": sum(x["quantity"] for x in entries),
                "outstanding": sum(x["outstanding"] for x in entries),
                "recovered": sum(x["recovered"] for x in entries),
                "estimated_revenue": sum(x["estimated_revenue"] or 0 for x in entries),
                "estimated_profit": sum(x["estimated_profit"] or 0 for x in entries),
                "unpriced": sum(x["outstanding"] for x in entries if x["estimated_revenue"] is None),
                "unknown_margin": sum(x["outstanding"] for x in entries if x["estimated_profit"] is None),
                "by_category": by_category, "by_reason": by_reason,
                "by_product": sorted(by_product.items(), key=lambda x: (-x[1], x[0])),
                "recovery_log": [row(r, "id demand_id sale_id quantity accepted product_id")
                                 | {"product": self.products[r.product_id].name} for r in self.recoveries
                                 if any(d["id"] == r.demand_id for d in entries)]}

    def inventory(self):
        expiry = []
        for batch in self.batches:
            if batch.quantity <= 0:
                continue
            days = (batch.expires - self.today).days if batch.expires else None
            state = batch.status
            if state == "active" and days is not None:
                state = "expired" if days < 0 else "expiring" if days <= NEAR_EXPIRY else "active"
            if state == "active":
                continue
            expiry.append(row(batch, "id product_id quantity purchased expires")
                          | {"product": self.products[batch.product_id].name,
                             "state": state, "days": days,
                             "value": batch.quantity * batch.cost if batch.cost is not None else None})
        products = [row(p, "id name category brand size unit price cost low_stock shelf_days lead_days")
                    | {"stock": self.stock[p.id]} for p in self.products.values()]
        batches = [row(b, "id product_id quantity cost purchased expires status")
                   | {"product": self.products[b.product_id].name} for b in self.batches if b.quantity > 0]
        return {"products": products, "batches": batches,
                "expiry": sorted(expiry, key=lambda x: x["days"] if x["days"] is not None else 999),
                "low": [p for p in products if p["stock"] <= p["low_stock"]],
                "risk_total": sum(x["value"] or 0 for x in expiry if x["state"] == "expiring")}

    def accounts(self):
        accounts = []
        for customer in self.customers.values():
            entries = sorted((e for e in self.credits if e.customer_id == customer.id), key=lambda e: (e.day, e.id))
            repayments = sum(e.amount for e in entries if e.kind == "repayment")
            open_lots = []
            for entry in entries:
                if entry.kind != "credit":
                    continue
                applied = min(entry.amount, repayments)
                repayments -= applied
                if entry.amount > applied:
                    open_lots.append((entry, entry.amount - applied))
            overdue = sum(balance for entry, balance in open_lots if entry.due and entry.due < self.today)
            oldest = min(((entry.due or entry.day) for entry, _ in open_lots), default=None)
            accounts.append(row(customer, "id name") | {
                "balance": sum(amount for _, amount in open_lots), "overdue": overdue, "oldest": oldest,
                "age_days": max(0, (self.today - oldest).days) if oldest else 0,
                "transactions": [row(e, "id amount kind day due sale_id") for e in reversed(entries)],
            })
        return accounts

    def supplier_prices(self):
        grouped = defaultdict(list)
        for entry in self.purchases:
            grouped[(entry.supplier_id, entry.product_id)].append(entry)
        rows = []
        for (supplier_id, product_id), entries in grouped.items():
            entries.sort(key=lambda e: (e.day, e.id), reverse=True)
            latest = entries[0]
            previous = entries[1].cost if len(entries) > 1 else None
            product, supplier = self.products[product_id], self.suppliers[supplier_id]
            change = latest.cost - previous if previous is not None else None
            rows.append({"product_id": product_id, "product": product.name, "size": product.size, "unit": product.unit,
                         "supplier": supplier.name, "lead_days": supplier.lead_days, "current": latest.cost,
                         "previous": previous, "change": change, "pct": round(change / previous * 100, 1) if previous else None,
                         "margin": product.price - latest.cost if product.price is not None else None,
                         "previous_margin": product.price - previous if product.price is not None and previous is not None else None,
                         "date": latest.day, "history": [row(e, "id quantity cost day") for e in entries]})
        return sorted(rows, key=lambda p: (p["product"], p["current"], p["supplier"]))

    def forecast(self):
        sold, missed = defaultdict(int), defaultdict(int)
        observed = defaultdict(set)
        sample_days = [self.today - timedelta(days=age) for age in range(1, 15)]
        for sale, item in self.sales:
            sold[item.product_id, sale.day] += item.quantity
            observed[item.product_id].add(sale.day)
        for demand in self.demands:
            if demand.product_id:
                missed[demand.product_id, demand.day] += max(0, demand.quantity - self.recovered[demand.id])
                observed[demand.product_id].add(demand.day)
        leads = defaultdict(list)
        for comparison in self.supplier_prices():
            leads[comparison["product_id"]].append(comparison["lead_days"])
        result = []
        for p in self.products.values():
            def weighted(series):
                return sum(series[p.id, day] * (14-index) for index, day in enumerate(sample_days)) / 105
            daily_sales, unmet = weighted(sold), weighted(missed)
            daily = daily_sales + unmet
            lead = min(leads[p.id], default=p.lead_days)
            horizon = min(p.shelf_days, lead + 1)
            target = ceil(daily * horizon)
            available_at_arrival = max(0, self.stock[p.id] - ceil(daily * lead))
            expiring = sum(b.quantity for b in self.usable_batches[p.id]
                           if b.expires and b.expires < self.today + timedelta(days=lead))
            available_at_arrival = min(available_at_arrival, max(0, self.stock[p.id] - expiring))
            sample = len(set(sample_days) & observed[p.id])
            result.append({"id": p.id, "name": p.name, "unit": p.unit, "stock": self.stock[p.id],
                           "price": p.price, "cost": p.cost, "shelf_days": p.shelf_days, "lead_days": lead,
                           "stock_at_arrival": available_at_arrival, "horizon": horizon, "target": target,
                           "expiry_units": expiring, "daily_sales": round(daily_sales, 2),
                           "daily_unmet": round(unmet, 2), "daily": round(daily, 2),
                           "quantity": max(0, target-available_at_arrival), "sample": sample, "low_confidence": sample < 7})
        return sorted(result, key=lambda p: (-p["daily_unmet"], -p["daily"], p["name"]))

    def plan(self, budget, product=None, limit=None):
        lines, remaining = [], budget
        items = [f for f in self.forecast() if f["cost"] and f["price"] is not None and f["price"] > f["cost"]]
        items.sort(key=lambda f: (f["daily_unmet"] * 3 + f["daily"] + (f["price"]-f["cost"])/f["cost"]
                                  - min(f["expiry_units"], f["daily"]) * .25), reverse=True)
        for item in items:
            target = min(item["quantity"], limit) if item["id"] == product and limit is not None else item["quantity"]
            quantity = min(target, remaining // item["cost"])
            if quantity <= 0:
                continue
            spend = quantity * item["cost"]
            remaining -= spend
            lines.append(item | {"recommended_units": quantity, "spend": spend,
                                 "estimated_profit": quantity * (item["price"]-item["cost"])})
        return {"budget": budget, "spent": budget-remaining, "remaining": remaining,
                "estimated_profit": sum(x["estimated_profit"] for x in lines), "items": lines}

    def alternatives(self, demand):
        original = self.products.get(demand.product_id)
        outstanding = demand.quantity-self.recovered[demand.id]
        if not original or outstanding <= 0:
            return []
        candidates = [p for p in self.products.values() if p.id != original.id and p.category == original.category
                      and p.unit == original.unit and self.stock[p.id] > 0 and p.price is not None]
        candidates.sort(key=lambda p: (p.size != original.size, p.brand != original.brand,
                                      abs((original.price or p.price)-p.price), -self.stock[p.id]))
        return [row(p, "id name brand size unit price") | {"available": self.stock[p.id],
                "max_quantity": min(outstanding, self.stock[p.id]),
                "nearest_expiry": min((b.expires for b in self.usable_batches[p.id] if b.quantity and b.expires), default=None)}
                for p in candidates]

    def ledger(self, period="month"):
        start = self.today - timedelta(days=DAYS[period]-1)
        sales = [{"id": sale.id, "type": "sale", "name": self.products[item.product_id].name,
                  "day": sale.day, "quantity": item.quantity, "amount": item.price*item.quantity,
                  "profit": item.price*item.quantity-item.total_cost if item.total_cost is not None else None,
                  "source": sale.source} for sale, item in self.sales if start <= sale.day <= self.today]
        demands = [{"id": d["id"], "type": "demand", "name": d["product_name"], "day": d["day"],
                    "quantity": d["quantity"], "amount": d["estimated_revenue"], "profit": d["estimated_profit"]}
                   for d in self.demand(period)["items"]]
        credits = [{"id": e.id, "type": e.kind, "name": self.customers[e.customer_id].name,
                    "day": e.day, "quantity": None, "amount": e.amount, "profit": None}
                   for e in self.credits if start <= e.day <= self.today]
        purchases = [{"id": p.id, "type": "purchase", "name": self.products[p.product_id].name, "day": p.day,
                      "quantity": p.quantity, "amount": p.quantity*p.cost, "profit": None}
                     for p in self.purchases if start <= p.day <= self.today]
        return sorted(sales + demands + credits + purchases, key=lambda e: (e["day"], e["id"]), reverse=True)

    def insights(self):
        inv, forecast = self.inventory(), self.forecast()
        states = {r.key: r.state for r in self.rows(Recommendation)}
        entries = []
        def add(key, title, severity, amount, **facts):
            entries.append({"key": key, "type": title, "severity": severity, "amount": amount,
                            "facts": facts, "state": states.get(key, "open")})
        today_missed = defaultdict(int)
        for demand in self.demands:
            if demand.day == self.today and demand.product_id:
                today_missed[demand.product_id] += max(0, demand.quantity-self.recovered[demand.id])
        for product in forecast:
            product_id, name = product["id"], product["name"]
            if product["quantity"] and (product["stock"] <= self.products[product_id].low_stock or product["daily_unmet"] >= 2):
                urgency = 4 if today_missed[product_id] else 3 if product["stock"] < product["daily"] else 2
                add(f"restock:{product_id}", "restock", urgency, product["quantity"] * (product["cost"] or 0),
                    product=name, quantity=product["quantity"], daily=product["daily"], stock=product["stock"])
            if product["stock"] >= 12 and product["stock"] > product["daily"] * 12:
                add(f"overstock:{product_id}", "overstock", 1, product["stock"] * (product["cost"] or 0),
                    product=name, stock=product["stock"], daily=product["daily"])
        expiring = defaultdict(list)
        for entry in inv["expiry"]:
            if entry["state"] == "expiring":
                expiring[entry["product_id"]].append(entry)
        for product_id, batches in expiring.items():
            add(f"rotate:{product_id}", "rotate", 3 if min(b["days"] for b in batches)==0 else 2,
                sum(b["value"] or 0 for b in batches), product=batches[0]["product"],
                quantity=sum(b["quantity"] for b in batches), days=min(b["days"] for b in batches))
        increases = {}
        for increase in self.supplier_prices():
            if (increase["change"] or 0) <= 0:
                continue
            previous = increases.get(increase["product_id"])
            if previous is None or increase["change"] > previous["change"]:
                increases[increase["product_id"]] = increase
        for product_id, increase in increases.items():
            add(f"supplier:{product_id}", "supplier", 2, increase["change"], product=increase["product"],
                supplier=increase["supplier"], pct=increase["pct"])
            if increase["previous_margin"] and increase["margin"] < increase["previous_margin"]*.8:
                add(f"margin:{product_id}", "margin", 2, increase["change"], product=increase["product"],
                    margin=increase["margin"], old_margin=increase["previous_margin"])
        overdue = sum(c["overdue"] for c in self.accounts())
        if overdue:
            add("credit", "credit", 2, overdue)
        return sorted(entries, key=lambda x: (-x["severity"], -x["amount"], x["key"]))

    def dashboard(self, period):
        start = self.today - timedelta(days=DAYS[period] - 1)
        demand = self.demand(period)
        totals = {"sales":0, "gross_profit":0, "sales_missing_cost":0, "credit":sum(c["balance"] for c in self.accounts()),
                  "missed_revenue":demand["estimated_revenue"], "missed_profit":demand["estimated_profit"]}
        trend = {start+timedelta(days=i): {"date":start+timedelta(days=i), "sales":0, "missed":0, "demand":0}
                 for i in range(DAYS[period])}
        for sale, item in self.sales:
            if sale.day not in trend:
                continue
            value = item.price * item.quantity
            totals["sales"] += value
            trend[sale.day]["sales"] += value
            if item.total_cost is not None:
                totals["gross_profit"] += value - item.total_cost
            else:
                totals["sales_missing_cost"] += value
        for entry in demand["items"]:
            trend[entry["day"]]["missed"] += entry["estimated_revenue"] or 0
            trend[entry["day"]]["demand"] += entry["outstanding"]
        inventory = self.inventory()
        alerts = self.insights()
        return {"date": self.today, "period": period, "totals": totals, "trend": list(trend.values()),
                "low": inventory["low"], "risk_total": inventory["risk_total"], "expiry": inventory["expiry"],
                "top": demand["by_product"][:5], "unpriced": demand["unpriced"],
                "recent": self.ledger(period)[:7], "recommendations": [a for a in alerts if a["state"] == "open"][:4]}

    def reminders(self):
        return [row(r, "id quantity due product_id") | {"name": self.products[r.product_id].name}
                for r in sorted(self.rows(Reminder, Reminder.reversed.is_(False)), key=lambda x:(x.due, x.id))]

    def simulate(self, payload):
        product = next((x for x in self.forecast() if x["id"] == payload.product_id), None)
        if not product or product["price"] is None or product["cost"] is None:
            raise ValueError("Select a product with a known selling price and cost.")
        cost, price = payload.supplier_cost or product["cost"], payload.selling_price or product["price"]
        units = payload.additional_units
        if payload.budget is not None:
            units = min(units, payload.budget // cost)
        demand = ceil(product["daily"] * product["horizon"])
        stock = product["stock"]
        base_sold, new_sold = min(stock, demand), min(stock+units, demand)
        return {"product": product, "purchased": units, "demand": demand, "cost": cost, "price": price,
                "sold": new_sold, "additional_sold": new_sold-base_sold,
                "purchase_cost": units*cost, "revenue_change": new_sold*price-base_sold*product["price"],
                "gross_profit_change": new_sold*price-(base_sold*product["cost"]+(new_sold-base_sold)*cost)
                                       -base_sold*(product["price"]-product["cost"]),
                "at_risk": max(0, units-max(0, demand-stock))*cost,
                "baseline_at_risk": max(0, stock-demand)*product["cost"],
                "remaining_budget": payload.budget-units*cost if payload.budget is not None else None}
