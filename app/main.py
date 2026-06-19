import os
import re
import shutil
import uuid
from datetime import datetime, time, timedelta
from pathlib import Path

from fastapi import Depends, FastAPI, File, Form, HTTPException, Query, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from sqlalchemy import func, or_, select
from sqlalchemy.orm import Session

from app.database import Base, engine, get_db
from app.models import Batch, Order, Product
from app.pdf_parser import LabelItem, count_pages, parse_guide, parse_labels
from app.schemas import BatchRead, OrderRead, ProductRead, QueueRead, ScanRead


Base.metadata.create_all(bind=engine)

BASE_DIR = Path(__file__).resolve().parent
STATIC_DIR = BASE_DIR / "static"
UPLOAD_DIR = Path(os.getenv("UPLOAD_DIR", "./uploads"))
UPLOAD_DIR.mkdir(parents=True, exist_ok=True)
PRODUCT_IMAGE_DIR = UPLOAD_DIR / "product_images"
PRODUCT_IMAGE_DIR.mkdir(parents=True, exist_ok=True)

app = FastAPI(
    title="Conferência Amazon MVP",
    description="API para cruzar Guia de Remessa e Etiquetas de Envio por Order ID.",
    version="0.2.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.middleware("http")
async def add_no_cache_headers(request, call_next):
    response = await call_next(request)
    if request.url.path == "/" or request.url.path.startswith("/static/"):
        response.headers["Cache-Control"] = "no-store, no-cache, must-revalidate, max-age=0"
        response.headers["Pragma"] = "no-cache"
        response.headers["Expires"] = "0"
        if request.url.path == "/" or request.url.path.endswith(".html"):
            response.headers["Content-Type"] = "text/html; charset=utf-8"
        elif request.url.path.endswith(".js"):
            response.headers["Content-Type"] = "application/javascript; charset=utf-8"
        elif request.url.path.endswith(".css"):
            response.headers["Content-Type"] = "text/css; charset=utf-8"
    return response


app.mount("/static", StaticFiles(directory=STATIC_DIR), name="static")
app.mount("/uploads", StaticFiles(directory=UPLOAD_DIR), name="uploads")


@app.get("/")
def index():
    return FileResponse(STATIC_DIR / "index.html")


@app.get("/health")
def health():
    return {"status": "ok"}


@app.post("/api/batches", response_model=QueueRead, status_code=201)
def create_batch(
    shipping_labels: UploadFile = File(...),
    remittance_guide: UploadFile = File(...),
    db: Session = Depends(get_db),
):
    validate_pdf(shipping_labels)
    validate_pdf(remittance_guide)

    now = f"{datetime.now().strftime('%Y%m%d-%H%M%S')}-{uuid.uuid4().hex[:8]}"
    labels_path = save_upload(shipping_labels, f"{now}-etiquetas.pdf")
    guide_path = save_upload(remittance_guide, f"{now}-guia.pdf")

    labels = parse_labels(labels_path)
    guide_items = parse_guide(guide_path)
    validate_document_roles(labels_path, guide_path, labels, guide_items)
    upsert_products_from_guide_items(guide_items, db)
    label_page_count = count_pages(labels_path)

    labels_with_order = [label for label in labels if label.order_id]
    guide_by_order = {item.order_id: item for item in guide_items}

    if not labels and guide_items and label_page_count == len(guide_items):
        labels = [
            LabelItem(order_id=item.order_id, tracking_code=None, read_method="sequence", page_number=index)
            for index, item in enumerate(guide_items, start=1)
        ]
    elif (
        labels
        and guide_items
        and label_page_count == len(guide_items)
        and (len(labels_with_order) < len(guide_items) or len(labels_with_order) != len(labels))
    ):
        labels = fill_unread_label_pages(labels, guide_items, guide_by_order)
    elif labels and guide_items and label_page_count == len(guide_items):
        labels = correct_unmatched_label_pages(labels, guide_items, guide_by_order)
    else:
        labels = labels_with_order

    batch = Batch(
        shipping_labels_file=shipping_labels.filename or labels_path.name,
        remittance_file=remittance_guide.filename or guide_path.name,
        label_count=len(labels),
        guide_count=len(guide_items),
    )
    db.add(batch)
    db.flush()

    active_order_ids = get_active_order_id_set(db)
    skipped_order_ids: list[str] = []
    seen: set[str] = set()
    for sequence, label in enumerate(labels, start=1):
        if not label.order_id:
            continue
        if normalize_order_id(label.order_id) in active_order_ids:
            seen.add(label.order_id)
            skipped_order_ids.append(label.order_id)
            continue
        guide = guide_by_order.get(label.order_id)
        seen.add(label.order_id)
        db.add(
            Order(
                batch_id=batch.id,
                sequence=sequence,
                order_id=label.order_id,
                tracking_code=label.tracking_code,
                sku=guide.sku if guide else None,
                product_name=guide.product_name if guide else None,
                quantity=guide.quantity if guide else 1,
                label_found=True,
                guide_found=guide is not None,
                notes=build_order_note(guide is not None, label.tracking_code is None, label.read_method),
            )
        )

    sequence = len(labels) + 1
    for guide in guide_items:
        if guide.order_id in seen:
            continue
        if normalize_order_id(guide.order_id) in active_order_ids:
            skipped_order_ids.append(guide.order_id)
            continue
        db.add(
            Order(
                batch_id=batch.id,
                sequence=sequence,
                order_id=guide.order_id,
                tracking_code=None,
                sku=guide.sku,
                product_name=guide.product_name,
                quantity=guide.quantity,
                label_found=False,
                guide_found=True,
                notes="Pedido encontrado na guia, mas não encontrado nas etiquetas.",
            )
        )
        sequence += 1

    db.flush()
    refresh_batch_counts(batch, db)
    db.commit()
    queue = build_current_queue(db)
    queue["skipped_order_ids"] = sorted(set(skipped_order_ids))
    return queue


@app.get("/api/batches/latest", response_model=BatchRead)
def latest_batch(db: Session = Depends(get_db)):
    batch = db.scalars(select(Batch).order_by(Batch.created_at.desc())).first()
    if not batch:
        raise HTTPException(status_code=404, detail="Nenhum lote encontrado")
    return batch


@app.get("/api/batches/{batch_id}", response_model=BatchRead)
def get_batch(batch_id: int, db: Session = Depends(get_db)):
    batch = db.get(Batch, batch_id)
    if not batch:
        raise HTTPException(status_code=404, detail="Lote não encontrado")
    return batch


@app.get("/api/queue/current", response_model=QueueRead)
def current_queue(db: Session = Depends(get_db)):
    return build_current_queue(db)


@app.get("/api/queue/scan/{code}", response_model=ScanRead)
def scan_current_queue(code: str, db: Session = Depends(get_db)):
    normalized = code.strip().upper()
    active_order_ids = [order.id for order in get_active_orders(db)]
    if not active_order_ids:
        return ScanRead(found=False, order=None, message="Nenhum pedido ativo na fila.")

    order = db.scalars(
        select(Order).where(
            Order.id.in_(active_order_ids),
            or_(
                func.upper(Order.order_id) == normalized,
                func.upper(Order.tracking_code) == normalized,
            ),
        )
    ).first()

    if not order:
        return ScanRead(found=False, order=None, message="Código não encontrado na fila atual.")
    return ScanRead(found=True, order=order, message="Pedido encontrado.")


@app.get("/api/batches/{batch_id}/scan/{code}", response_model=ScanRead)
def scan_code(batch_id: int, code: str, db: Session = Depends(get_db)):
    normalized = code.strip().upper()
    order = db.scalars(
        select(Order).where(
            Order.batch_id == batch_id,
            or_(
                func.upper(Order.order_id) == normalized,
                func.upper(Order.tracking_code) == normalized,
            ),
        )
    ).first()

    if not order:
        return ScanRead(found=False, order=None, message="Código não encontrado neste lote.")
    return ScanRead(found=True, order=order, message="Pedido encontrado.")


@app.get("/api/products", response_model=list[ProductRead])
def list_products(
    q: str | None = Query(default=None),
    db: Session = Depends(get_db),
):
    upsert_products_from_existing_orders(db)
    db.commit()
    statement = select(Product).order_by(Product.sku)
    if q:
        term = f"%{q.strip()}%"
        statement = (
            select(Product)
            .where(or_(Product.sku.ilike(term), Product.description.ilike(term)))
            .order_by(Product.sku)
        )
    return db.scalars(statement).all()


@app.post("/api/products/scan/{sku}", response_model=ProductRead, status_code=201)
def scan_or_create_product(sku: str, db: Session = Depends(get_db)):
    return get_or_create_product_by_sku(sku, db)


@app.get("/api/products/sku/{sku}", response_model=ProductRead)
def get_product_by_sku(sku: str, db: Session = Depends(get_db)):
    return get_or_create_product_by_sku(sku, db)


@app.patch("/api/products/{product_id}", response_model=ProductRead)
def update_product(
    product_id: int,
    sku: str | None = Form(default=None),
    description: str | None = Form(default=None),
    db: Session = Depends(get_db),
):
    product = db.get(Product, product_id)
    if not product:
        raise HTTPException(status_code=404, detail="Produto não encontrado")
    if sku is not None:
        normalized = normalize_sku(sku)
        if not normalized:
            raise HTTPException(status_code=400, detail="SKU invalido")
        duplicate = db.scalars(
            select(Product).where(func.upper(Product.sku) == normalized, Product.id != product_id)
        ).first()
        if duplicate:
            raise HTTPException(status_code=400, detail="Já existe produto cadastrado com este SKU")
        product.sku = normalized
    product.description = description
    product.updated_at = datetime.now()
    db.commit()
    db.refresh(product)
    return product


@app.delete("/api/products/{product_id}", status_code=204)
def delete_product(product_id: int, db: Session = Depends(get_db)):
    product = db.get(Product, product_id)
    if not product:
        raise HTTPException(status_code=404, detail="Produto não encontrado")
    db.delete(product)
    db.commit()
    return None


@app.post("/api/products/{product_id}/image", response_model=ProductRead)
def upload_product_image(
    product_id: int,
    image: UploadFile = File(...),
    db: Session = Depends(get_db),
):
    product = db.get(Product, product_id)
    if not product:
        raise HTTPException(status_code=404, detail="Produto não encontrado")
    return save_product_image(product, image, db)


@app.post("/api/products/sku/{sku}/image", response_model=ProductRead)
def upload_product_image_by_sku(
    sku: str,
    image: UploadFile = File(...),
    db: Session = Depends(get_db),
):
    product = get_or_create_product_by_sku(sku, db)
    return save_product_image(product, image, db)


@app.post("/api/product-images/sku/{sku}", response_model=ProductRead)
def upload_product_image_by_sku_safe_path(
    sku: str,
    image: UploadFile = File(...),
    db: Session = Depends(get_db),
):
    product = get_or_create_product_by_sku(sku, db)
    return save_product_image(product, image, db)


@app.patch("/api/orders/{order_id}/check", response_model=OrderRead)
def check_order(order_id: int, db: Session = Depends(get_db)):
    order = db.get(Order, order_id)
    if not order:
        raise HTTPException(status_code=404, detail="Pedido não encontrado")
    order.checked = True
    order.checked_at = datetime.now()
    db.commit()
    db.refresh(order)
    return order


@app.delete("/api/batches/{batch_id}", status_code=204)
def delete_batch(batch_id: int, db: Session = Depends(get_db)):
    batch = db.get(Batch, batch_id)
    if not batch:
        raise HTTPException(status_code=404, detail="Lote não encontrado")
    db.delete(batch)
    db.commit()
    return None


def validate_pdf(file: UploadFile):
    if file.content_type not in {"application/pdf", "application/x-pdf"}:
        raise HTTPException(status_code=400, detail=f"{file.filename} precisa ser PDF")


def save_upload(file: UploadFile, filename: str) -> Path:
    path = UPLOAD_DIR / filename
    with path.open("wb") as output:
        shutil.copyfileobj(file.file, output)
    return path


def validate_document_roles(
    labels_path: Path,
    guide_path: Path,
    labels: list[LabelItem],
    guide_items,
):
    if guide_items:
        return

    guide_items_from_label_file = parse_guide(labels_path)
    labels_from_guide_file = parse_labels(guide_path)
    if guide_items_from_label_file and labels_from_guide_file:
        raise HTTPException(
            status_code=400,
            detail=(
                "Os arquivos parecem invertidos. Envie as Etiquetas de Envio no primeiro campo "
                "e a Guia de Remessa no segundo campo."
            ),
        )

    if labels_from_guide_file and not guide_items_from_label_file:
        raise HTTPException(
            status_code=400,
            detail=(
                "O arquivo enviado como Guia de Remessa parece ser um PDF de etiquetas. "
                "Confira os campos e tente novamente."
            ),
        )

    if labels and not guide_items:
        raise HTTPException(
            status_code=400,
            detail=(
                "A Guia de Remessa não foi reconhecida. Verifique se o segundo arquivo é a guia correta "
                "com Order ID, SKU, produto e quantidade."
            ),
        )


def refresh_batch_counts(batch: Batch, db: Session):
    orders = db.scalars(select(Order).where(Order.batch_id == batch.id)).all()
    batch.matched_count = sum(1 for order in orders if order.label_found and order.guide_found)
    batch.error_count = sum(1 for order in orders if not order.label_found or not order.guide_found)


def build_current_queue(db: Session) -> dict:
    orders = get_active_orders(db)
    serialized_orders = [serialize_order(order) for order in orders]
    now = datetime.now()
    return {
        "id": 0,
        "shipping_labels_file": "Fila operacional acumulada",
        "remittance_file": "Pedidos ativos",
        "label_count": len([order for order in orders if order.label_found]),
        "guide_count": len([order for order in orders if order.guide_found]),
        "matched_count": len([order for order in orders if order.label_found and order.guide_found]),
        "error_count": len([order for order in orders if not order.label_found or not order.guide_found]),
        "created_at": now,
        "orders": serialized_orders,
    }


def get_active_orders(db: Session) -> list[Order]:
    cutoff = current_operational_cutoff()
    orders = db.scalars(
        select(Order)
        .join(Batch)
        .where(or_(Order.checked.is_(False), Order.checked_at >= cutoff))
        .order_by(Order.checked, Batch.created_at, Order.id)
    ).all()
    best_by_order_id: dict[str, Order] = {}
    for order in orders:
        normalized = normalize_order_id(order.order_id)
        if not normalized:
            continue
        current = best_by_order_id.get(normalized)
        if current is None or active_order_score(order) > active_order_score(current):
            best_by_order_id[normalized] = order
    return sorted(
        best_by_order_id.values(),
        key=lambda order: (order.checked, order.batch.created_at if order.batch else datetime.min, order.id),
    )


def get_active_order_id_set(db: Session) -> set[str]:
    return {normalize_order_id(order.order_id) for order in get_active_orders(db)}


def normalize_order_id(order_id: str | None) -> str:
    digits = re.sub(r"\D", "", order_id or "")
    if len(digits) != 17:
        return ""
    return f"{digits[:3]}-{digits[3:10]}-{digits[10:]}"


def active_order_score(order: Order) -> tuple[int, int, int, datetime, int]:
    valid_order_id = 1 if normalize_order_id(order.order_id) else 0
    matched = 1 if order.label_found and order.guide_found else 0
    has_guide = 1 if order.guide_found else 0
    has_label = 1 if order.label_found else 0
    created_at = order.batch.created_at if order.batch else datetime.min
    return (valid_order_id, matched, has_guide, has_label, created_at, order.id)


def serialize_order(order: Order) -> dict:
    return {
        "id": order.id,
        "sequence": order.sequence,
        "order_id": order.order_id,
        "tracking_code": order.tracking_code,
        "sku": order.sku,
        "product_name": order.product_name,
        "quantity": order.quantity,
        "label_found": order.label_found,
        "guide_found": order.guide_found,
        "checked": order.checked,
        "notes": order.notes,
        "checked_at": order.checked_at,
        "upload_created_at": order.batch.created_at if order.batch else None,
    }


def current_operational_cutoff() -> datetime:
    now = datetime.now()
    today_cutoff = datetime.combine(now.date(), time(hour=14))
    if now >= today_cutoff:
        return today_cutoff
    return today_cutoff - timedelta(days=1)


def build_order_note(guide_found: bool, missing_tracking: bool, read_method: str) -> str | None:
    if not guide_found:
        return "Pedido encontrado na etiqueta, mas não encontrado na guia."
    if read_method == "sequence":
        return "Etiqueta associada por sequência; o Order ID da etiqueta não foi validado por OCR."
    if read_method == "sequence_after_ocr_miss":
        return "OCR não leu esta etiqueta; pedido associado por sequência da página."
    if read_method == "sequence_with_tracking":
        return "OCR não leu o Order ID desta etiqueta; rastreio lido e pedido associado por sequência da página."
    if read_method == "sequence_corrected_ocr":
        return "OCR leu o Order ID da etiqueta de forma incompleta; pedido corrigido pela sequência da página."
    if read_method == "ocr" and missing_tracking:
        return "Order ID da etiqueta lido por OCR; rastreio não foi identificado automaticamente."
    if missing_tracking:
        return "Etiqueta lida; rastreio não foi identificado automaticamente."
    return None


def upsert_products_from_guide_items(guide_items, db: Session):
    seen = {sku for sku in db.scalars(select(Product.sku)).all()}
    for guide in guide_items:
        sku_list = split_skus(guide.sku)
        descriptions = split_descriptions(guide.product_name, len(sku_list))
        for index, sku in enumerate(sku_list):
            if sku in seen:
                continue
            existing = db.scalars(select(Product).where(func.upper(Product.sku) == sku)).first()
            if existing:
                if not existing.description and descriptions[index]:
                    existing.description = descriptions[index]
                    existing.updated_at = datetime.now()
                seen.add(sku)
                continue
            db.add(Product(sku=sku, description=descriptions[index]))
            seen.add(sku)


def get_or_create_product_by_sku(sku: str, db: Session) -> Product:
    normalized = normalize_sku(sku)
    if not normalized:
        raise HTTPException(status_code=400, detail="SKU invalido")

    product = db.scalars(select(Product).where(func.upper(Product.sku) == normalized)).first()
    if product:
        return product

    order = db.scalars(
        select(Order)
        .where(Order.sku.isnot(None), func.upper(Order.sku).contains(normalized))
        .order_by(Order.id.desc())
    ).first()
    product = Product(
        sku=normalized,
        description=order.product_name if order else None,
    )
    db.add(product)
    db.commit()
    db.refresh(product)
    return product


def save_product_image(product: Product, image: UploadFile, db: Session) -> Product:
    if image.content_type not in {"image/jpeg", "image/png", "image/webp"}:
        raise HTTPException(status_code=400, detail="Imagem precisa ser JPG, PNG ou WEBP")

    extension = Path(image.filename or "").suffix.lower()
    if extension not in {".jpg", ".jpeg", ".png", ".webp"}:
        extension = ".jpg"
    filename = f"product-{product.id}-{uuid.uuid4().hex}{extension}"
    image_path = PRODUCT_IMAGE_DIR / filename
    with image_path.open("wb") as output:
        shutil.copyfileobj(image.file, output)

    product.image_path = f"/uploads/product_images/{filename}"
    product.updated_at = datetime.now()
    db.commit()
    db.refresh(product)
    return product


def upsert_products_from_existing_orders(db: Session):
    orders = db.scalars(select(Order).where(Order.sku.isnot(None))).all()
    seen = {sku for sku in db.scalars(select(Product.sku)).all()}
    for order in orders:
        sku_list = split_skus(order.sku)
        descriptions = split_descriptions(order.product_name, len(sku_list))
        for index, sku in enumerate(sku_list):
            if sku in seen:
                continue
            existing = db.scalars(select(Product).where(func.upper(Product.sku) == sku)).first()
            if existing:
                if not existing.description and descriptions[index]:
                    existing.description = descriptions[index]
                    existing.updated_at = datetime.now()
                seen.add(sku)
                continue
            db.add(Product(sku=sku, description=descriptions[index]))
            seen.add(sku)


def split_skus(value: str | None) -> list[str]:
    if not value:
        return []
    return [sku for sku in (normalize_sku(item) for item in value.split(",")) if sku]


def split_descriptions(value: str | None, expected: int) -> list[str | None]:
    if expected <= 0:
        return []
    if not value:
        return [None] * expected
    parts = [part.strip() for part in value.split(";") if part.strip()]
    if len(parts) < expected:
        parts.extend([parts[-1] if parts else None] * (expected - len(parts)))
    return parts[:expected]


def normalize_sku(value: str | None) -> str:
    return (value or "").strip().upper()


def fill_unread_label_pages(labels: list[LabelItem], guide_items, guide_by_order: dict[str, object]) -> list[LabelItem]:
    by_page = {label.page_number: label for label in labels if label.page_number is not None}
    filled: list[LabelItem] = []

    for page_number, guide in enumerate(guide_items, start=1):
        label = by_page.get(page_number)
        if label and label.order_id and label.order_id in guide_by_order:
            filled.append(label)
            continue

        filled.append(
            LabelItem(
                order_id=guide.order_id,
                tracking_code=label.tracking_code if label else None,
                read_method="sequence_with_tracking" if label and label.tracking_code else "sequence_after_ocr_miss",
                page_number=page_number,
            )
        )

    return filled


def correct_unmatched_label_pages(labels: list[LabelItem], guide_items, guide_by_order: dict[str, object]) -> list[LabelItem]:
    corrected: list[LabelItem] = []

    for label in labels:
        if label.order_id in guide_by_order:
            corrected.append(label)
            continue

        if label.page_number and 1 <= label.page_number <= len(guide_items):
            guide = guide_items[label.page_number - 1]
            corrected.append(
                LabelItem(
                    order_id=guide.order_id,
                    tracking_code=label.tracking_code,
                    read_method="sequence_corrected_ocr",
                    page_number=label.page_number,
                )
            )
            continue

        corrected.append(label)

    return corrected
