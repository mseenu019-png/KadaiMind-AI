from datetime import date
from typing import Annotated, Literal
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, StringConstraints, model_validator

Language = Literal["en", "ta", "hi", "tanglish", "hinglish"]
Label = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=80)]
Quantity = Annotated[int, Field(strict=True, ge=1, le=10_000)]
Money = Annotated[int, Field(strict=True, ge=1, le=100_000_000)]
Reason = Literal["stockout", "brand", "size", "price", "not_stocked"]
Kind = Literal["demand", "sale", "credit", "repayment", "inventory", "stock_update", "purchase",
               "reminder", "recovery", "undo", "decision", "waste", "price_update"]


class StrictModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


class ConversationTurn(StrictModel):
    role: Literal["user", "assistant"]
    text: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=700)]


class Interpret(StrictModel):
    transcript: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=3000)]
    language: Language = "en"
    source: Literal["typed", "speech", "demo"] = "typed"
    request_id: UUID
    uncertain: bool = False
    session_id: UUID | None = None
    allow_external_ai: bool = False
    converse: bool = False
    history: list[ConversationTurn] = Field(default_factory=list, max_length=6)


class Draft(StrictModel):
    kind: Kind
    product_id: int | None = Field(default=None, gt=0)
    product_name: Label | None = None
    customer_id: int | None = Field(default=None, gt=0)
    customer: Label | None = None
    customer_choices: list[dict] | None = None
    quantity: Quantity | None = None
    stock_target: Annotated[int, Field(strict=True, ge=0, le=10_000)] | None = None
    customers: Quantity | None = None
    reason: Reason | None = None
    amount: Money | None = None
    cost: Money | None = None
    price: Money | None = None
    price_before: Money | None = None
    supplier: Label | None = None
    due: date | None = None
    expires: date | None = None
    demand_id: int | None = Field(default=None, gt=0)
    batch_id: int | None = Field(default=None, gt=0)
    waste_state: Literal["expired", "damaged"] | None = None
    accepted: bool | None = None
    target: UUID | None = None
    uncertain: bool = False
    key: Label | None = None
    state: Literal["accepted", "dismissed"] | None = None

    def compact(self):
        return self.model_dump(mode="json", exclude_none=True, exclude_defaults=True)


class Patch(StrictModel):
    version: int = Field(gt=0)
    quantity: Quantity | None = None
    stock_target: Annotated[int, Field(strict=True, ge=0, le=10_000)] | None = None
    amount: Money | None = None
    cost: Money | None = None
    price: Money | None = None
    product_name: Label | None = None
    customer: Label | None = None
    customer_id: int | None = Field(default=None, gt=0)
    due: date | None = None
    expires: date | None = None
    supplier: Label | None = None


class Selection(StrictModel):
    id: UUID
    version: int = Field(gt=0)


class Confirm(StrictModel):
    operations: list[Selection] = Field(min_length=1, max_length=15)

    @model_validator(mode="after")
    def unique_operations(self):
        if len({entry.id for entry in self.operations}) != len(self.operations):
            raise ValueError("Each operation can be selected only once.")
        return self


class Prepare(StrictModel):
    request_id: UUID
    language: Language = "en"
    draft: Draft


class Preferences(StrictModel):
    language: Language | None = None
    theme: Literal["light", "dark"] | None = None
    quick_voice: bool | None = None


class Onboarding(StrictModel):
    name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)]
    kind: Literal["kirana", "street_vendor", "grocer", "retail"]
    language: Language = "en"
    demo: bool = False


class AddProduct(StrictModel):
    name: Label
    category: Label
    brand: Label
    size: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=30)]
    unit: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=20)]
    price: Money | None = None
    cost: Money | None = None
    low_stock: Quantity = 5
    shelf_days: Annotated[int, Field(ge=1, le=1000)] = 30
    lead_days: Annotated[int, Field(ge=1, le=30)] = 1


class AddAlias(StrictModel):
    alias: Label


class Simulation(StrictModel):
    product_id: int = Field(gt=0)
    additional_units: Annotated[int, Field(strict=True, ge=0, le=10_000)] = 10
    supplier_cost: Money | None = None
    selling_price: Money | None = None
    budget: Money | None = None
