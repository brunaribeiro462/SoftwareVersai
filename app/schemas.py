from datetime import datetime

from pydantic import BaseModel, ConfigDict


class OrderRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    sequence: int
    order_id: str
    tracking_code: str | None
    sku: str | None
    product_name: str | None
    quantity: int
    label_found: bool
    guide_found: bool
    checked: bool
    notes: str | None
    checked_at: datetime | None
    upload_created_at: datetime | None = None


class BatchRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    shipping_labels_file: str
    remittance_file: str
    label_count: int
    guide_count: int
    matched_count: int
    error_count: int
    created_at: datetime
    orders: list[OrderRead]


class QueueRead(BaseModel):
    id: int
    shipping_labels_file: str
    remittance_file: str
    label_count: int
    guide_count: int
    matched_count: int
    error_count: int
    created_at: datetime
    orders: list[OrderRead]
    skipped_order_ids: list[str] = []


class ScanRead(BaseModel):
    found: bool
    order: OrderRead | None = None
    message: str


class ProductRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    sku: str
    description: str | None
    image_path: str | None
    created_at: datetime
    updated_at: datetime | None
