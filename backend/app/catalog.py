from datetime import timedelta
from uuid import uuid4

from sqlalchemy import delete, select

from .database import business_day
from .models import (Audit, Batch, Credit, Customer, Demand, Preference, Product, ProductAlias,
                     Purchase, Recommendation, Reminder, Sale, SaleItem, Shop, Supplier, VoiceSession)

# Name, category, brand, size, unit, price, cost, initial available stock, shelf life, aliases.
CATALOG = [
    ("Milk", "Dairy", "Lotus Dairy", "500 ml", "packet", 30, 25, 4, 3, "milk|paal|pal|doodh|dudh|பால்|दूध"),
    ("Toned Milk", "Dairy", "Meadow Dairy", "500 ml", "packet", 28, 22, 18, 4, "toned milk|டோன்டு பால்|टोंड दूध"),
    ("Bread", "Bakery", "Oven House", "400 g", "loaf", 42, 32, 7, 5, "bread|rotti|பிரெட்|ब्रेड"),
    ("Rice", "Staples", "Delta Choice", "1 kg", "kg", 65, 50, 24, 120, "rice|arisi|chawal|அரிசி|चावल"),
    ("Eggs", "Fresh", "Farm Basket", "1 pc", "piece", 7, 5, 26, 14, "eggs|egg|muttai|anda|முட்டை|अंडे"),
    ("Biscuits", "Snacks", "Biscuit Mill", "100 g", "packet", 20, 14, 32, 90, "biscuits|biscuit|பிஸ்கட்|बिस्कुट"),
    ("Sugar", "Staples", "Sweet Fields", "1 kg", "kg", 48, 42, 32, 180, "sugar|sakkarai|chini|சர்க்கரை|चीनी"),
    ("Cooking Oil", "Staples", "Golden Press", "1 L", "bottle", 148, 125, 8, 180, "cooking oil|oil|ennai|tel|எண்ணெய்|तेल"),
    ("Tea Powder", "Beverages", "Nilgiri Cup", "250 g", "packet", 115, 88, 14, 180, "tea powder|tea|chai|தேயிலை|चाय"),
    ("Toor Dal", "Staples", "Delta Choice", "1 kg", "kg", 160, 130, 17, 150, "toor dal|dal|paruppu|துவரம் பருப்பு|अरहर दाल"),
    ("Soap", "Household", "Everyday Care", "100 g", "bar", 35, 26, 42, 365, "soap|sabon|sabun|சோப்பு|साबुन"),
]


def get_shop(db, shop_id):
    return db.get(Shop, shop_id)


def create_shop(db, demo=True, name=None, kind="kirana", language="en"):
    shop = Shop(id=str(uuid4()), name=name or ("Sri Lakshmi Stores" if demo else "My shop"), kind=kind, demo=demo)
    db.add(shop)
    db.flush()
    db.add(Preference(shop_id=shop.id, language=language))
    if demo:
        seed(db, shop.id)
    return shop


def clear_demo(db, shop_id):
    # Cascades remove rows beneath products, sales and sessions. All deletes are shop-scoped.
    for model in (Audit, VoiceSession, Recommendation, Reminder, Purchase, Credit, Demand,
                  Sale, ProductAlias, Product, Customer, Supplier):
        db.execute(delete(model).where(model.shop_id == shop_id))
    seed(db, shop_id)


def seed(db, shop_id):
    if db.scalar(select(Product.id).where(Product.shop_id == shop_id).limit(1)):
        return
    today = business_day()
    products = []
    for name, category, brand, size, unit, price, cost, stock, shelf, aliases in CATALOG:
        product = Product(shop_id=shop_id, name=name, category=category, brand=brand, size=size,
                          unit=unit, price=price * 100, cost=cost * 100, shelf_days=shelf,
                          low_stock=8 if name in {"Milk", "Eggs"} else 5)
        db.add(product)
        db.flush()
        products.append(product)
        db.add_all(ProductAlias(shop_id=shop_id, product_id=product.id, alias=alias) for alias in aliases.split("|"))
        expiry = today + timedelta(days=(1 if name in {"Milk", "Bread"} else min(shelf, 23)))
        db.add(Batch(product_id=product.id, quantity=stock, cost=product.cost,
                     purchased=today - timedelta(days=1), expires=expiry))
    db.add(Batch(product_id=products[2].id, quantity=3, cost=3200,
                 purchased=today - timedelta(days=6), expires=today - timedelta(days=1)))
    db.add(Batch(product_id=products[4].id, quantity=4, cost=500, purchased=today, status="damaged"))
    customers = [Customer(shop_id=shop_id, name=name, alias=alias) for name, alias in
                 [("Ravi", "ravi"), ("Meena", "meena"), ("Kavitha", "kavitha")]]
    suppliers = [Supplier(shop_id=shop_id, name=name, lead_days=lead) for name, lead in
                 [("Kaveri Wholesale", 1), ("Mylapore Market", 2)]]
    db.add_all(customers + suppliers)
    db.flush()
    for age in range(31, -1, -1):
        day = today - timedelta(days=age)
        for index, product in enumerate(products):
            quantity = (21 if index == 0 else 4 + index % 5) + (age * 7 + index * 3) % 9 - 3
            sale = Sale(shop_id=shop_id, day=day, source="seed")
            db.add(sale)
            db.flush()
            db.add(SaleItem(sale_id=sale.id, product_id=product.id, quantity=quantity, price=product.price,
                            unit_cost=product.cost, total_cost=product.cost * quantity))
        for index in ([0, 2, 7] if age % 4 == 1 else [0, 3] if age % 3 == 0 else [2]):
            if age == 0:
                continue  # The flagship workflow begins with zero missed revenue today.
            product = products[index]
            db.add(Demand(shop_id=shop_id, product_id=product.id, product_name=product.name,
                          quantity=2 + (age * (index + 1)) % 6, reason="stockout" if index != 7 else "size",
                          price=product.price, cost=product.cost, day=day))
        if age in {30, 25, 19, 12, 6, 2}:
            for index in (0, 2, 3, 4, 7):
                product = products[index]
                for supplier_index, supplier in enumerate(suppliers):
                    cost = product.cost - (500 if index == 3 and age >= 6 else 0) + supplier_index * 100
                    db.add(Purchase(shop_id=shop_id, supplier_id=supplier.id, product_id=product.id,
                                    quantity=20 + index * 2, cost=cost, day=day))
    for index, (customer, amount) in enumerate(zip(customers, [82000, 53500, 26000], strict=True)):
        db.add(Credit(shop_id=shop_id, customer_id=customer.id, amount=amount, kind="credit",
                      day=today - timedelta(days=12 + index * 4), due=today + timedelta(days=index * 8 - 4)))
        db.add(Credit(shop_id=shop_id, customer_id=customer.id, amount=10000 * (index + 1) // 2,
                      kind="repayment", day=today - timedelta(days=5 + index)))
    db.add(Reminder(shop_id=shop_id, product_id=products[0].id, quantity=20, due=today + timedelta(days=1)))
    db.flush()
