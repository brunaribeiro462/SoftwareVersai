import os
import re
import shutil
import subprocess
import tempfile
from dataclasses import dataclass
from pathlib import Path

import fitz


ORDER_RE = re.compile(r"\b(?:ORDER\s*ID|PEDIDO|ORDER|ID)[:\s#-]*([0-9A-Z]{3,}-[0-9A-Z-]{3,}|[0-9]{3,}-[0-9]{3,}-[0-9]{3,})\b", re.I)
AMAZON_ORDER_RE = re.compile(r"\b\d{3}-\d{7}-\d{7}\b")
SKU_RE = re.compile(r"\b(?:SKU|COD\.?\s*PRODUTO|CODIGO\s*DO\s*PRODUTO)[:\s#-]*([A-Z0-9._/-]{3,})\b", re.I)
QTY_RE = re.compile(r"\b(?:QTD|QTDE|QUANTIDADE|QTY)[:\s]*([0-9]{1,4})\b", re.I)
TRACKING_RE = re.compile(r"\bTBR[0-9]{9,14}\b|\b(?:AMZL|AMZ|BR)[0-9A-Z]{8,18}\b", re.I)


@dataclass
class GuideItem:
    order_id: str
    sku: str | None
    product_name: str | None
    quantity: int


@dataclass
class LabelItem:
    order_id: str | None
    tracking_code: str | None
    read_method: str = "text"
    page_number: int | None = None


def extract_text(pdf_path: Path) -> str:
    with fitz.open(pdf_path) as doc:
        return "\n".join(page.get_text("text") for page in doc)


def extract_pages_text(pdf_path: Path, use_ocr: bool = False) -> list[str]:
    with fitz.open(pdf_path) as doc:
        pages: list[str] = []
        for page in doc:
            text = normalize(page.get_text("text"))
            if use_ocr and not text:
                text = normalize(extract_page_text_ocr(page))
            pages.append(text)
        return pages


def extract_page_text_ocr(page: fitz.Page) -> str:
    if os.getenv("ENABLE_OCR", "true").lower() not in {"1", "true", "yes", "sim"}:
        return ""

    language = os.getenv("OCR_LANGUAGE", "eng")
    dpi = int(os.getenv("OCR_DPI", "250"))
    try:
        textpage = page.get_textpage_ocr(language=language, dpi=dpi, full=True)
        return page.get_text("text", textpage=textpage)
    except Exception:
        return ""


def count_pages(pdf_path: Path) -> int:
    with fitz.open(pdf_path) as doc:
        return doc.page_count


def parse_guide(pdf_path: Path) -> list[GuideItem]:
    pages = extract_pages_text(pdf_path)
    items: list[GuideItem] = []

    for page_text in pages:
        for block in split_guide_blocks(page_text):
            order_id = find_order_id(block)
            if not order_id:
                continue

            parsed_items = parse_guide_order_items(block, order_id)
            if parsed_items:
                items.extend(parsed_items)
                continue

            sku = find_first(SKU_RE, block)
            quantity = parse_quantity(block)
            product_name = infer_product_name(block, order_id, sku)
            items.append(
                GuideItem(
                    order_id=order_id,
                    sku=sku,
                    product_name=product_name,
                    quantity=quantity,
                )
            )

    return merge_guide_items(items)


def parse_labels(pdf_path: Path) -> list[LabelItem]:
    direct_pages = extract_pages_text(pdf_path)
    pages = extract_pages_text(pdf_path, use_ocr=True)
    labels: list[LabelItem] = []

    with fitz.open(pdf_path) as doc:
        for index, page_text in enumerate(pages):
            page = doc[index]
            direct_text = direct_pages[index] if index < len(direct_pages) else ""
            read_method = "text" if direct_text else "ocr"

            order_id = find_order_id(page_text)
            if not order_id:
                order_crop_text = ocr_page_region(page, "order_id")
                order_id = find_order_id(order_crop_text)
                if order_id:
                    page_text = f"{page_text}\n{order_crop_text}"
                    read_method = "ocr_crop_order"

            tracking_code = find_tracking(page_text, order_id or "")
            if not tracking_code:
                tracking_crop_text = ocr_page_region(page, "tracking")
                tracking_code = find_tracking(tracking_crop_text, order_id or "")
                if tracking_code and read_method == "ocr":
                    read_method = "ocr_crop_tracking"

            if not order_id and not tracking_code:
                continue

            labels.append(
                LabelItem(
                    order_id=order_id,
                    tracking_code=tracking_code,
                    read_method=read_method,
                    page_number=index + 1,
                )
            )

    return labels


def ocr_page_region(page: fitz.Page, region_name: str) -> str:
    if os.getenv("ENABLE_OCR", "true").lower() not in {"1", "true", "yes", "sim"}:
        return ""
    if shutil.which("tesseract") is None:
        return ""

    rect = page.rect
    region = get_label_region(rect, region_name)
    pixmap = page.get_pixmap(matrix=fitz.Matrix(3, 3), clip=region, alpha=False)

    with tempfile.TemporaryDirectory() as temp_dir:
        image_path = Path(temp_dir) / f"{region_name}.png"
        output_base = Path(temp_dir) / "ocr"
        pixmap.save(image_path)

        command = [
            "tesseract",
            str(image_path),
            str(output_base),
            "-l",
            os.getenv("OCR_LANGUAGE", "eng"),
            "--psm",
            "6",
        ]

        try:
            subprocess.run(command, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            return (output_base.with_suffix(".txt")).read_text(encoding="utf-8", errors="ignore")
        except Exception:
            return ""


def get_label_region(rect: fitz.Rect, region_name: str) -> fitz.Rect:
    if region_name == "order_id":
        return fitz.Rect(
            rect.x0 + rect.width * 0.04,
            rect.y0 + rect.height * 0.25,
            rect.x0 + rect.width * 0.58,
            rect.y0 + rect.height * 0.38,
        )

    if region_name == "tracking":
        return fitz.Rect(
            rect.x0 + rect.width * 0.08,
            rect.y0 + rect.height * 0.42,
            rect.x0 + rect.width * 0.48,
            rect.y0 + rect.height * 0.56,
        )

    return rect


def normalize(text: str) -> str:
    return "\n".join(line.strip() for line in text.replace("\r", "\n").splitlines() if line.strip())


def split_by_order(text: str) -> list[str]:
    matches = list(AMAZON_ORDER_RE.finditer(text))
    if not matches:
        matches = list(ORDER_RE.finditer(text))
    if not matches:
        return []

    blocks = []
    for index, match in enumerate(matches):
        start = max(0, match.start() - 250)
        end = matches[index + 1].start() if index + 1 < len(matches) else len(text)
        blocks.append(text[start:end])
    return blocks


def split_guide_blocks(text: str) -> list[str]:
    matches = list(re.finditer(r"ID do pedido:\s*\d{3}-\d{7}-\d{7}", text, re.I))
    if not matches:
        order_id = find_order_id(text)
        return [text] if order_id else []

    blocks = []
    for index, match in enumerate(matches):
        end = matches[index + 1].start() if index + 1 < len(matches) else len(text)
        blocks.append(text[match.start() : end])
    return blocks


def parse_guide_order_items(text: str, order_id: str) -> list[GuideItem]:
    lines = text.splitlines()
    sku_indexes = [index for index, line in enumerate(lines) if line.startswith("SKU:")]
    if not sku_indexes:
        return []

    items: list[GuideItem] = []
    for position, sku_index in enumerate(sku_indexes):
        sku = lines[sku_index].split("SKU:", 1)[1].strip().upper()
        start = find_item_start(lines, sku_index)
        product_lines = [
            line.strip()
            for line in lines[start:sku_index]
            if is_product_line(line)
        ]
        product_name = " ".join(product_lines)[:240] if product_lines else None
        quantity = parse_item_quantity(lines, start, sku_index)
        items.append(
            GuideItem(
                order_id=order_id,
                sku=sku,
                product_name=product_name,
                quantity=quantity,
            )
        )

    return items


def find_item_start(lines: list[str], sku_index: int) -> int:
    for index in range(sku_index - 1, -1, -1):
        if lines[index].strip().isdigit():
            return index + 1
    details = next((i for i, line in enumerate(lines[:sku_index]) if line.strip() == "Detalhes do produto"), None)
    return details + 1 if details is not None else max(0, sku_index - 5)


def parse_item_quantity(lines: list[str], start: int, sku_index: int) -> int:
    for index in range(start - 1, -1, -1):
        value = lines[index].strip()
        if value.isdigit():
            return max(1, int(value))
    return 1


def is_product_line(line: str) -> bool:
    value = line.strip()
    if not value or value.isdigit():
        return False
    ignored = {
        "Quantidade",
        "Detalhes do produto",
        "Preco unitario",
        "Preço unitário",
        "Total do pedido",
        "Condição: Novo",
    }
    if value in ignored:
        return False
    if value.startswith(("ASIN:", "SKU:", "ID do item do pedido:", "R$", "Subtotal", "Total do produto")):
        return False
    return True


def find_order_id(text: str) -> str | None:
    text = normalize_code_text(text)
    match = AMAZON_ORDER_RE.search(text)
    if match:
        return match.group(0)
    match = ORDER_RE.search(text)
    return match.group(1).upper() if match else None


def find_first(pattern: re.Pattern[str], text: str) -> str | None:
    match = pattern.search(text)
    return match.group(1).strip().upper() if match else None


def parse_quantity(text: str) -> int:
    lines = text.splitlines()
    for index, line in enumerate(lines):
        if line.strip().lower() == "quantidade":
            for candidate in lines[index + 1 : index + 5]:
                if candidate.strip().isdigit():
                    return max(1, int(candidate.strip()))

    match = QTY_RE.search(text)
    return max(1, int(match.group(1))) if match else 1


def find_tracking(text: str, order_id: str) -> str | None:
    text = normalize_code_text(text)
    candidates = [item.group(0).upper() for item in TRACKING_RE.finditer(text)]
    compact_order = order_id.replace("-", "").upper()
    preferred = [candidate for candidate in candidates if candidate.startswith("TBR")]
    candidates = preferred + [candidate for candidate in candidates if candidate not in preferred]
    for candidate in candidates:
        if candidate.replace("-", "") != compact_order and not candidate.isdigit() and len(candidate) >= 8:
            return candidate
    return None


def normalize_code_text(text: str) -> str:
    normalized = text.upper()
    normalized = normalized.replace("—", "-").replace("–", "-").replace("−", "-")
    normalized = normalized.replace(" /", "/").replace("/ ", "/")
    normalized = re.sub(r"\s*-\s*", "-", normalized)
    normalized = re.sub(r"-{2,}", "-", normalized)
    normalized = re.sub(r"(TBR[0-9]{1,12})[/\\|]([0-9])", r"\g<1>7\2", normalized)
    normalized = re.sub(r"\bORDER\s+LD\b", "ORDER ID", normalized)
    return normalized


def infer_product_name(text: str, order_id: str, sku: str | None) -> str | None:
    lines = text.splitlines()
    details = next((i for i, line in enumerate(lines) if line.strip() == "Detalhes do produto"), None)
    end = next((i for i, line in enumerate(lines) if line.startswith("SKU:")), None)
    if details is not None and end is not None and details < end:
        product_lines = [
            line.strip()
            for line in lines[details + 1 : end]
            if line.strip()
            and not line.strip().isdigit()
            and line.strip() not in {"Preco unitario", "Preço unitário", "Total do pedido"}
        ]
        return " ".join(product_lines)[:240] if product_lines else None

    start = next((i for i, line in enumerate(lines) if line.strip().isdigit()), None)
    if start is not None and end is not None and start < end:
        product_lines = [line.strip() for line in lines[start + 1 : end] if line.strip()]
        return " ".join(product_lines)[:240] if product_lines else None

    useful = []
    for line in lines:
        if (
            order_id in line
            or (sku and sku in line)
            or AMAZON_ORDER_RE.search(line)
            or SKU_RE.search(line)
            or QTY_RE.search(line)
            or line.startswith("https://")
            or line in {"Amazon", "Detalhes do produto", "Preco unitario", "Total do pedido"}
        ):
            continue
        if len(line) > 5:
            useful.append(line)
    return useful[-1][:240] if useful else None


def merge_guide_items(items: list[GuideItem]) -> list[GuideItem]:
    grouped: dict[str, GuideItem] = {}
    for item in items:
        if item.order_id not in grouped:
            grouped[item.order_id] = item
            continue
        current = grouped[item.order_id]
        current.quantity += item.quantity
        if item.sku and current.sku and item.sku != current.sku:
            current.sku = f"{current.sku}, {item.sku}"
        elif item.sku and not current.sku:
            current.sku = item.sku
        if item.product_name and current.product_name and item.product_name != current.product_name:
            current.product_name = f"{current.product_name}; {item.product_name}"
        elif item.product_name and not current.product_name:
            current.product_name = item.product_name
    return list(grouped.values())
