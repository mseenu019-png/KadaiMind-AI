import os
from contextlib import contextmanager
from datetime import date, datetime, timezone
from zoneinfo import ZoneInfo

from sqlalchemy import create_engine, event, text
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

KOLKATA = ZoneInfo("Asia/Kolkata")
DATABASE_URL = os.getenv("DATABASE_URL", "sqlite:///./kadaimind.db")


def business_day() -> date:
    return datetime.now(KOLKATA).date()


def utc_now() -> datetime:
    return datetime.now(timezone.utc).replace(tzinfo=None)


class Base(DeclarativeBase):
    pass


def make_engine(url: str):
    if url.startswith("postgresql://"):
        url = url.replace("postgresql://", "postgresql+psycopg://", 1)
    options = {"connect_args": {"check_same_thread": False, "timeout": 15}} if url.startswith("sqlite") else {}
    engine = create_engine(url, pool_pre_ping=True, **options)
    if engine.dialect.name == "sqlite":
        @event.listens_for(engine, "connect")
        def configure_sqlite(connection, _record):
            connection.execute("PRAGMA foreign_keys=ON")
            connection.execute("PRAGMA busy_timeout=15000")
    return engine


def session_factory(engine):
    return sessionmaker(engine, expire_on_commit=False)


@contextmanager
def transaction(db: Session, shop_id: str | None = None):
    """Serialize shop mutations, including duplicate confirmation and stock allocation."""
    try:
        dialect = db.get_bind().dialect.name
        if dialect == "sqlite":
            db.execute(text("BEGIN IMMEDIATE"))
        elif shop_id:
            db.execute(text("SELECT id FROM shops WHERE id=:id FOR UPDATE"), {"id": shop_id})
        yield
        db.commit()
    except Exception:
        db.rollback()
        raise
