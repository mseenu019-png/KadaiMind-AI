from sqlalchemy import Boolean, Column, Date, DateTime, ForeignKey, Index, Integer, JSON, String, UniqueConstraint

from .database import Base, business_day, utc_now


class Shop(Base):
    __tablename__ = "shops"
    id = Column(String(36), primary_key=True)
    name = Column(String(100), nullable=False)
    kind = Column(String(40), default="kirana", nullable=False)
    demo = Column(Boolean, default=False, nullable=False)
    created_at = Column(DateTime, default=utc_now, nullable=False)


class Preference(Base):
    __tablename__ = "preferences"
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), primary_key=True)
    language = Column(String(15), default="en", nullable=False)
    theme = Column(String(10), default="light", nullable=False)
    quick_voice = Column(Boolean, default=False, nullable=False)


class Product(Base):
    __tablename__ = "products"
    __table_args__ = (UniqueConstraint("shop_id", "name"),)
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), index=True, nullable=False)
    name = Column(String(80), nullable=False)
    category = Column(String(40), nullable=False)
    brand = Column(String(40), nullable=False)
    size = Column(String(30), nullable=False)
    unit = Column(String(20), nullable=False)
    price = Column(Integer)
    cost = Column(Integer)
    low_stock = Column(Integer, default=5, nullable=False)
    shelf_days = Column(Integer, default=30, nullable=False)
    lead_days = Column(Integer, default=1, nullable=False)


class ProductAlias(Base):
    __tablename__ = "product_aliases"
    __table_args__ = (UniqueConstraint("shop_id", "alias"),)
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), nullable=False)
    product_id = Column(ForeignKey("products.id", ondelete="CASCADE"), nullable=False)
    alias = Column(String(80), nullable=False)


class Batch(Base):
    __tablename__ = "batches"
    id = Column(Integer, primary_key=True)
    product_id = Column(ForeignKey("products.id", ondelete="CASCADE"), index=True, nullable=False)
    quantity = Column(Integer, nullable=False)
    cost = Column(Integer)
    purchased = Column(Date, default=business_day, nullable=False)
    expires = Column(Date)
    status = Column(String(12), default="active", nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)


class Customer(Base):
    __tablename__ = "customers"
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), index=True, nullable=False)
    name = Column(String(80), nullable=False)
    alias = Column(String(80), index=True)


class Supplier(Base):
    __tablename__ = "suppliers"
    __table_args__ = (UniqueConstraint("shop_id", "name"),)
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), nullable=False)
    name = Column(String(80), nullable=False)
    lead_days = Column(Integer, default=1, nullable=False)


class Sale(Base):
    __tablename__ = "sales"
    __table_args__ = (Index("ix_sales_shop_day", "shop_id", "day"),)
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), nullable=False)
    day = Column(Date, default=business_day, nullable=False)
    source = Column(String(12), default="retail", nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)


class SaleItem(Base):
    __tablename__ = "sale_items"
    id = Column(Integer, primary_key=True)
    sale_id = Column(ForeignKey("sales.id", ondelete="CASCADE"), index=True, nullable=False)
    product_id = Column(ForeignKey("products.id", ondelete="CASCADE"), nullable=False)
    quantity = Column(Integer, nullable=False)
    price = Column(Integer, nullable=False)
    unit_cost = Column(Integer)
    total_cost = Column(Integer)
    allocations = Column(JSON, default=list, nullable=False)


class Credit(Base):
    __tablename__ = "credit_transactions"
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), index=True, nullable=False)
    customer_id = Column(ForeignKey("customers.id", ondelete="CASCADE"), nullable=False)
    sale_id = Column(ForeignKey("sales.id", ondelete="SET NULL"))
    amount = Column(Integer, nullable=False)
    kind = Column(String(12), nullable=False)
    day = Column(Date, default=business_day, nullable=False)
    due = Column(Date)
    reversed = Column(Boolean, default=False, nullable=False)


class Purchase(Base):
    __tablename__ = "supplier_purchases"
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), index=True, nullable=False)
    supplier_id = Column(ForeignKey("suppliers.id", ondelete="CASCADE"), nullable=False)
    product_id = Column(ForeignKey("products.id", ondelete="CASCADE"), nullable=False)
    batch_id = Column(ForeignKey("batches.id", ondelete="SET NULL"))
    quantity = Column(Integer, nullable=False)
    cost = Column(Integer, nullable=False)
    day = Column(Date, default=business_day, nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)


class Demand(Base):
    __tablename__ = "unmet_demand"
    __table_args__ = (Index("ix_demand_shop_day", "shop_id", "day"),)
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), nullable=False)
    product_id = Column(ForeignKey("products.id", ondelete="CASCADE"))
    product_name = Column(String(80), nullable=False)
    quantity = Column(Integer, nullable=False)
    customers = Column(Integer)
    reason = Column(String(24), nullable=False)
    price = Column(Integer)
    cost = Column(Integer)
    day = Column(Date, default=business_day, nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)


class Recovery(Base):
    __tablename__ = "recovered_sales"
    id = Column(Integer, primary_key=True)
    demand_id = Column(ForeignKey("unmet_demand.id", ondelete="CASCADE"), index=True, nullable=False)
    sale_id = Column(ForeignKey("sales.id", ondelete="CASCADE"))
    product_id = Column(ForeignKey("products.id", ondelete="CASCADE"), nullable=False)
    quantity = Column(Integer, nullable=False)
    accepted = Column(Boolean, nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)


class Reminder(Base):
    __tablename__ = "purchase_reminders"
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), index=True, nullable=False)
    product_id = Column(ForeignKey("products.id", ondelete="CASCADE"), nullable=False)
    quantity = Column(Integer, nullable=False)
    due = Column(Date, nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)


class Recommendation(Base):
    __tablename__ = "recommendations"
    __table_args__ = (UniqueConstraint("shop_id", "key"),)
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), nullable=False)
    key = Column(String(80), nullable=False)
    state = Column(String(12), nullable=False)


class VoiceSession(Base):
    __tablename__ = "voice_sessions"
    id = Column(String(36), primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), index=True, nullable=False)
    language = Column(String(15), nullable=False)
    transcript = Column(String(3000), nullable=False)
    source = Column(String(12), nullable=False)
    created_at = Column(DateTime, default=utc_now, nullable=False)


class Operation(Base):
    __tablename__ = "pending_operations"
    id = Column(String(36), primary_key=True)
    session_id = Column(ForeignKey("voice_sessions.id", ondelete="CASCADE"), index=True, nullable=False)
    kind = Column(String(28), nullable=False)
    data = Column(JSON, nullable=False)
    status = Column(String(12), default="pending", nullable=False)
    version = Column(Integer, default=1, nullable=False)
    position = Column(Integer, default=0, nullable=False)
    result = Column(JSON)


class Audit(Base):
    __tablename__ = "audit_events"
    id = Column(Integer, primary_key=True)
    shop_id = Column(ForeignKey("shops.id", ondelete="CASCADE"), index=True, nullable=False)
    operation_id = Column(ForeignKey("pending_operations.id", ondelete="SET NULL"))
    action = Column(String(28), nullable=False)
    transcript = Column(String(3000), nullable=False, default="")
    details = Column(JSON, nullable=False)
    created_at = Column(DateTime, default=utc_now, nullable=False)
