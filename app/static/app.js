const steps = document.querySelectorAll(".step");
const screens = document.querySelectorAll(".screen");
const menuToggle = document.querySelector("#menu-toggle");
const sideMenu = document.querySelector("#side-menu");
const menuLinks = document.querySelectorAll(".menu-link");
const appViews = document.querySelectorAll(".app-view");
const uploadForm = document.querySelector("#upload-form");
const labelsInput = document.querySelector("#shipping-labels");
const guideInput = document.querySelector("#remittance-guide");
const labelsFile = document.querySelector("#labels-file");
const guideFile = document.querySelector("#guide-file");
const uploadResult = document.querySelector("#upload-result");
const scanInput = document.querySelector("#scan-input");
const scanButton = document.querySelector("#scan-button");
const scanResult = document.querySelector("#scan-result");
const pendingOrdersBody = document.querySelector("#pending-orders-body");
const checkedOrdersBody = document.querySelector("#checked-orders-body");
const summaryCards = document.querySelector("#summary-cards");
const issues = document.querySelector("#issues");
const productSkuInput = document.querySelector("#product-sku-input");
const productSkuButton = document.querySelector("#product-sku-button");
const productFilterInput = document.querySelector("#product-filter-input");
const productFilterButton = document.querySelector("#product-filter-button");
const productsStatus = document.querySelector("#products-status");
const productsGrid = document.querySelector("#products-grid");
const productViewButtons = document.querySelectorAll("[data-product-view-mode]");
const configBaseUrl = document.querySelector("#config-base-url");
const configCopyStatus = document.querySelector("#config-copy-status");

let currentBatch = null;
const productCache = new Map();
let productViewMode = localStorage.getItem("productViewMode") || "cards";

function setStep(name) {
  steps.forEach((step) => step.classList.toggle("active", step.dataset.step === name));
  screens.forEach((screen) => screen.classList.toggle("hidden", screen.id !== name));
  if (name === "separation") scanInput.focus();
}

function setView(name) {
  appViews.forEach((view) => view.classList.toggle("hidden", view.id !== name));
  menuLinks.forEach((link) => link.classList.toggle("active", link.dataset.view === name));
  if (name === "products-view") {
    updateProductViewButtons();
    loadProducts().catch((error) => showProductsStatus(error.message, "not-found"));
  }
  if (name === "api-config-view") renderApiConfig();
}

function formatFile(input, target) {
  const file = input.files[0];
  target.textContent = file ? `${file.name} - ${(file.size / 1024 / 1024).toFixed(2)} MB` : "Nenhum arquivo selecionado";
}

async function request(path, options = {}) {
  const response = await fetch(path, options);
  if (!response.ok) {
    const error = await response.json().catch(() => ({ detail: "Erro inesperado" }));
    throw new Error(error.detail || "Erro inesperado");
  }
  if (response.status === 204) return null;
  return response.json();
}

function renderBatch(batch) {
  currentBatch = batch;
  const allOk = batch.error_count === 0 && batch.label_count === batch.guide_count;

  uploadResult.classList.remove("hidden");
  uploadResult.innerHTML = `
    <strong>${allOk ? "Leitura concluída com sucesso!" : "Leitura concluída com pendências."}</strong>
    <p>${allOk ? "A quantidade de etiquetas bate com a quantidade da guia de remessa." : "Revise os pedidos com erro antes da expedição."}</p>
    ${renderSkippedOrders(batch.skipped_order_ids)}
    <div class="summary-grid">
      ${metric("Etiquetas lidas", batch.label_count)}
      ${metric("Pedidos na guia", batch.guide_count)}
      ${metric("Pedidos que deram certo", batch.matched_count)}
      ${metric("Erros", batch.error_count)}
    </div>
  `;

  renderOrders();
  renderSummary();
}

function metric(label, value) {
  return `<div class="metric"><span>${label}</span><strong>${value}</strong></div>`;
}

function renderSkippedOrders(orderIds = []) {
  if (!orderIds.length) return "";
  return `
    <div class="issue">
      <strong>Pedido já incluído na fila de conferência:</strong>
      ${orderIds.map((orderId) => escapeHtml(orderId)).join(", ")}
    </div>
  `;
}

function renderOrders() {
  if (!currentBatch) return;
  const pendingOrders = currentBatch.orders.filter((order) => !order.checked);
  const checkedOrders = currentBatch.orders.filter((order) => order.checked);
  pendingOrdersBody.innerHTML = renderOrderSection("Pendentes", pendingOrders);
  checkedOrdersBody.innerHTML = renderOrderSection("Já conferidos", checkedOrders);
  hydrateOrderImages();
}

function renderOrderSection(title, orders) {
  if (!orders.length) {
    return `
      <tr class="section-row">
        <td colspan="10">${title}</td>
      </tr>
      <tr>
        <td colspan="10" class="empty-table-row">Nenhum pedido nesta seção.</td>
      </tr>
    `;
  }
  return `
    <tr class="section-row">
      <td colspan="10">${title} <span>${orders.length}</span></td>
    </tr>
    ${orders.map((order) => renderOrderRow(order)).join("")}
  `;
}

function renderOrderRow(order) {
  const ok = order.label_found && order.guide_found;
  const status = order.checked ? "Conferido" : ok ? "Pendente" : "Erro";
  const className = order.checked ? "checked" : ok ? "ok" : "error";
  return `
    <tr>
      <td>${order.sequence}</td>
      <td><span class="upload-date">${formatUploadDate(order.upload_created_at)}</span></td>
      <td>${escapeHtml(order.order_id)}</td>
      <td>${escapeHtml(order.tracking_code || "-")}</td>
      <td>${escapeHtml(order.sku || "-")}</td>
      <td>${escapeHtml(order.product_name || "Produto não identificado pelo parser")}</td>
      <td>${order.quantity}</td>
      <td><span class="badge ${className}">${status}</span></td>
      <td data-order-image="${order.id}">${renderOrderImagePlaceholder(order.sku)}</td>
      <td>${order.checked ? "" : `<button class="primary" data-check="${order.id}" type="button">OK</button>`}</td>
    </tr>
  `;
}

function renderSummary() {
  if (!currentBatch) return;
  const checked = currentBatch.orders.filter((order) => order.checked).length;
  const pending = currentBatch.orders.filter((order) => order.label_found && order.guide_found && !order.checked).length;
  summaryCards.innerHTML = `
    ${metric("Etiquetas", currentBatch.label_count)}
    ${metric("Guia", currentBatch.guide_count)}
    ${metric("Conferidos", checked)}
    ${metric("Pendentes", pending)}
  `;

  const problemOrders = currentBatch.orders.filter((order) => !order.label_found || !order.guide_found);
  issues.innerHTML = problemOrders.length
    ? problemOrders.map((order) => `<div class="issue"><strong>${escapeHtml(order.order_id)}</strong> - ${escapeHtml(order.notes || "Divergência encontrada.")}</div>`).join("")
    : '<div class="success-box">Nenhuma divergência entre guia e etiquetas.</div>';
}

async function refreshBatch() {
  if (!currentBatch) return;
  currentBatch = await request("/api/queue/current");
  renderOrders();
  renderSummary();
}

async function loadLatestBatch() {
  try {
    const batch = await request("/api/queue/current");
    renderBatch(batch);
  } catch (error) {
    // Sem lote ainda: a tela inicial permanece vazia para o primeiro upload.
  }
}

async function scan() {
  if (!currentBatch) {
    scanResult.className = "scan-result not-found";
    scanResult.textContent = "Faça primeiro o upload dos PDFs.";
    return;
  }
  const code = scanInput.value.trim();
  if (!code) return;
  const result = await request(`/api/queue/scan/${encodeURIComponent(code)}`);
  if (!result.found) {
    scanResult.className = "scan-result not-found";
    scanResult.textContent = result.message;
    return;
  }
  const order = result.order;
  let product = null;
  if (order.sku) {
    product = await ensureProductsFromSku(order.sku).catch(() => null);
  }
  const firstSku = firstSkuFrom(order.sku);
  const hasProductImage = product && product.image_path;
  const productImage = hasProductImage
    ? `<div class="scan-product-image"><img src="${escapeHtml(product.image_path)}" alt="${escapeHtml(firstSku)}" /></div>`
    : firstSku
      ? `<div class="scan-product-image empty">Imagem não cadastrada</div>`
      : "";
  const imageAction = firstSku && !hasProductImage
    ? `<label class="scan-image-dropzone" data-scan-drop-sku="${escapeHtml(firstSku)}">
        <strong>Inserir imagem do produto</strong>
        <span>Arraste a imagem aqui ou selecione um arquivo</span>
        <small>Formatos aceitos: JPG, PNG ou WEBP</small>
        <input data-scan-image-sku="${escapeHtml(firstSku)}" type="file" accept="image/png,image/jpeg,image/webp" />
      </label>`
    : "";
  scanResult.className = "scan-result found";
  scanResult.innerHTML = `
    <strong>Pedido encontrado: ${escapeHtml(order.order_id)}</strong>
    ${productImage}
    <p>SKU: ${escapeHtml(order.sku || "-")} | Qtd: ${order.quantity}</p>
    <p>${escapeHtml(order.product_name || "Produto não identificado pelo parser")}</p>
    <button class="primary" data-check="${order.id}" type="button">Marcar como conferido</button>
    ${imageAction}
  `;
  scanInput.value = "";
}

async function loadProducts() {
  const query = productFilterInput.value.trim();
  const path = query ? `/api/products?q=${encodeURIComponent(query)}` : "/api/products";
  const products = await request(path);
  renderProducts(products);
}

function renderProducts(products) {
  updateProductViewButtons();
  productsStatus.className = "scan-result empty-state";
  productsStatus.textContent = products.length
    ? `${products.length} produto(s) encontrado(s).`
    : "Nenhum produto cadastrado para este filtro.";

  productsGrid.className = productViewMode === "table" ? "products-table-wrap" : "products-grid";
  productsGrid.innerHTML = productViewMode === "table" ? renderProductsTable(products) : renderProductsCards(products);
}

function renderProductsCards(products) {
  return products
    .map((product) => {
      const image = product.image_path
        ? `<img src="${escapeHtml(product.image_path)}" alt="${escapeHtml(product.sku)}" />`
        : "Imagem não cadastrada";
      return `
        <article class="product-card" data-product="${product.id}">
          <div class="product-image">${image}</div>
          <h2>#${product.id} - ${escapeHtml(product.sku)}</h2>
          <input class="product-sku-edit" data-sku="${product.id}" value="${escapeHtml(product.sku)}" />
          <textarea data-description="${product.id}" placeholder="Descrição do produto">${escapeHtml(product.description || "")}</textarea>
          <div class="product-card-actions">
            <button class="primary" data-save-product="${product.id}" type="button">Salvar alterações</button>
            <input data-image-product="${product.id}" type="file" accept="image/png,image/jpeg,image/webp" />
            <button class="danger" data-delete-product="${product.id}" type="button">Excluir produto</button>
          </div>
        </article>
      `;
    })
    .join("");
}

function renderProductsTable(products) {
  if (!products.length) return "";
  return `
    <table class="products-table">
      <thead>
        <tr>
          <th>ID</th>
          <th>Imagem</th>
          <th>SKU</th>
          <th>Descrição</th>
          <th>Acoes</th>
        </tr>
      </thead>
      <tbody>
        ${products
          .map((product) => {
            const image = product.image_path
              ? `<img class="product-table-image" src="${escapeHtml(product.image_path)}" alt="${escapeHtml(product.sku)}" />`
              : '<span class="image-status missing">Sem imagem</span>';
            return `
              <tr>
                <td>${product.id}</td>
                <td>${image}</td>
                <td><input class="product-sku-edit" data-sku="${product.id}" value="${escapeHtml(product.sku)}" /></td>
                <td><textarea data-description="${product.id}" placeholder="Descrição do produto">${escapeHtml(product.description || "")}</textarea></td>
                <td>
                  <div class="product-card-actions">
                    <button class="primary" data-save-product="${product.id}" type="button">Salvar alterações</button>
                    <input data-image-product="${product.id}" type="file" accept="image/png,image/jpeg,image/webp" />
                    <button class="danger" data-delete-product="${product.id}" type="button">Excluir produto</button>
                  </div>
                </td>
              </tr>
            `;
          })
          .join("")}
      </tbody>
    </table>
  `;
}

function updateProductViewButtons() {
  productViewButtons.forEach((button) => {
    button.classList.toggle("active", button.dataset.productViewMode === productViewMode);
  });
}

function setProductViewMode(mode) {
  productViewMode = mode === "table" ? "table" : "cards";
  localStorage.setItem("productViewMode", productViewMode);
  loadProducts().catch((error) => showProductsStatus(error.message, "not-found"));
}

function renderApiConfig() {
  configBaseUrl.textContent = window.location.origin;
}

async function copyConfigValue(id) {
  const element = document.querySelector(`#${id}`);
  if (!element) return;
  const value = element.textContent.trim();
  await navigator.clipboard.writeText(value);
  configCopyStatus.className = "scan-result found";
  configCopyStatus.textContent = `Copiado: ${value}`;
}

function showProductsStatus(message, className = "empty-state") {
  productsStatus.className = `scan-result ${className}`;
  productsStatus.textContent = message;
}

async function scanProductSku() {
  const sku = productSkuInput.value.trim();
  if (!sku) return;
  const product = await request(`/api/products/scan/${encodeURIComponent(sku)}`, { method: "POST" });
  productSkuInput.value = "";
  productFilterInput.value = product.sku;
  showProductsStatus(`SKU ${product.sku} cadastrado/localizado.`, "found");
  await loadProducts();
}

async function ensureProductsFromSku(value) {
  const skus = value.split(",").map((sku) => sku.trim()).filter(Boolean);
  const products = await Promise.all(skus.map((sku) => request(`/api/products/scan/${encodeURIComponent(sku)}`, { method: "POST" })));
  return products[0] || null;
}

function firstSkuFrom(value) {
  return (value || "").split(",").map((sku) => sku.trim()).filter(Boolean)[0] || "";
}

function formatUploadDate(value) {
  if (!value) return "-";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "-";
  return date.toLocaleString("pt-BR", {
    day: "2-digit",
    month: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function renderOrderImagePlaceholder(sku) {
  return firstSkuFrom(sku) ? '<span class="image-status pending">Carregando</span>' : '<span class="image-status empty">Sem SKU</span>';
}

async function hydrateOrderImages() {
  if (!currentBatch) return;
  const orders = currentBatch.orders.filter((order) => firstSkuFrom(order.sku));
  await Promise.all(
    orders.map(async (order) => {
      const sku = firstSkuFrom(order.sku);
      const cell = document.querySelector(`[data-order-image="${order.id}"]`);
      if (!cell) return;
      try {
        const product = await getProductBySku(sku);
        cell.innerHTML = product.image_path
          ? `<img class="order-thumb" src="${escapeHtml(product.image_path)}" alt="${escapeHtml(sku)}" />`
          : '<span class="image-status missing">Sem imagem</span>';
      } catch {
        cell.innerHTML = '<span class="image-status missing">Sem imagem</span>';
      }
    })
  );
}

async function getProductBySku(sku) {
  if (productCache.has(sku)) return productCache.get(sku);
  const product = await request(`/api/products/sku/${encodeURIComponent(sku)}`);
  productCache.set(sku, product);
  return product;
}

async function saveProductDescription(productId) {
  const textarea = document.querySelector(`[data-description="${productId}"]`);
  const skuInput = document.querySelector(`[data-sku="${productId}"]`);
  const formData = new FormData();
  formData.append("sku", skuInput.value.trim());
  formData.append("description", textarea.value.trim());
  await request(`/api/products/${productId}`, { method: "PATCH", body: formData });
  productCache.clear();
  showProductsStatus("Produto atualizado.", "found");
  await loadProducts();
  hydrateOrderImages();
}

async function deleteProduct(productId) {
  const confirmed = confirm("Excluir este produto cadastrado? Os pedidos já processados não serão apagados.");
  if (!confirmed) return;
  await request(`/api/products/${productId}`, { method: "DELETE" });
  productCache.clear();
  showProductsStatus("Produto excluido.", "found");
  await loadProducts();
  hydrateOrderImages();
}

async function uploadProductImage(productId, file) {
  const formData = new FormData();
  formData.append("image", file);
  await request(`/api/products/${productId}/image`, { method: "POST", body: formData });
  productCache.clear();
  showProductsStatus("Imagem atualizada.", "found");
  await loadProducts();
  hydrateOrderImages();
}

async function uploadProductImageBySku(sku, file) {
  const formData = new FormData();
  formData.append("image", file);
  const product = await request(`/api/product-images/sku/${encodeURIComponent(sku)}`, { method: "POST", body: formData });
  productCache.set(product.sku, product);
  scanResult.className = "scan-result found";
  scanResult.innerHTML = `
    <strong>Imagem do produto atualizada.</strong>
    <div class="scan-product-image">
      <img src="${escapeHtml(product.image_path)}" alt="${escapeHtml(product.sku)}" />
    </div>
    <p>SKU: ${escapeHtml(product.sku)}</p>
  `;
  hydrateOrderImages();
}

function escapeHtml(value) {
  return String(value)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#039;");
}

menuToggle.addEventListener("click", () => sideMenu.classList.toggle("collapsed"));
menuLinks.forEach((link) => link.addEventListener("click", () => setView(link.dataset.view)));
steps.forEach((step) => step.addEventListener("click", () => setStep(step.dataset.step)));
labelsInput.addEventListener("change", () => formatFile(labelsInput, labelsFile));
guideInput.addEventListener("change", () => formatFile(guideInput, guideFile));

uploadForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const formData = new FormData(uploadForm);
  uploadResult.classList.remove("hidden");
  uploadResult.textContent = "Lendo PDFs e cruzando pedidos...";
  try {
    const batch = await request("/api/batches", { method: "POST", body: formData });
    renderBatch(batch);
  } catch (error) {
    uploadResult.textContent = error.message;
  }
});

scanButton.addEventListener("click", () => scan().catch((error) => (scanResult.textContent = error.message)));
scanInput.addEventListener("keydown", (event) => {
  if (event.key === "Enter") scan().catch((error) => (scanResult.textContent = error.message));
});
productSkuButton.addEventListener("click", () => scanProductSku().catch((error) => showProductsStatus(error.message, "not-found")));
productSkuInput.addEventListener("keydown", (event) => {
  if (event.key === "Enter") scanProductSku().catch((error) => showProductsStatus(error.message, "not-found"));
});
productFilterButton.addEventListener("click", () => loadProducts().catch((error) => showProductsStatus(error.message, "not-found")));
productFilterInput.addEventListener("keydown", (event) => {
  if (event.key === "Enter") loadProducts().catch((error) => showProductsStatus(error.message, "not-found"));
});
productViewButtons.forEach((button) => {
  button.addEventListener("click", () => setProductViewMode(button.dataset.productViewMode));
});
updateProductViewButtons();
loadLatestBatch();

document.addEventListener("click", async (event) => {
  const copyConfigId = event.target.dataset.copyConfig;
  if (copyConfigId) {
    await copyConfigValue(copyConfigId).catch(() => {
      configCopyStatus.className = "scan-result not-found";
      configCopyStatus.textContent = "Não foi possível copiar automaticamente.";
    });
  }

  const id = event.target.dataset.check;
  if (id) {
    await request(`/api/orders/${id}/check`, { method: "PATCH" });
    await refreshBatch();
    if (event.target.closest("#scan-result")) {
      scanResult.className = "scan-result found";
      scanResult.textContent = "Pedido marcado como conferido.";
    }
  }

  const productId = event.target.dataset.saveProduct;
  if (productId) {
    await saveProductDescription(productId);
  }

  const deleteProductId = event.target.dataset.deleteProduct;
  if (deleteProductId) {
    await deleteProduct(deleteProductId).catch((error) => showProductsStatus(error.message, "not-found"));
  }
});

document.addEventListener("change", async (event) => {
  const productId = event.target.dataset.imageProduct;
  const scanSku = event.target.dataset.scanImageSku;
  const file = event.target.files && event.target.files[0];
  if (!file) return;
  if (productId) {
    await uploadProductImage(productId, file).catch((error) => showProductsStatus(error.message, "not-found"));
  }
  if (scanSku) {
    await uploadProductImageBySku(scanSku, file).catch((error) => {
      scanResult.className = "scan-result not-found";
      scanResult.textContent = error.message;
    });
  }
});

document.addEventListener("dragover", (event) => {
  const dropzone = event.target.closest("[data-scan-drop-sku]");
  if (!dropzone) return;
  event.preventDefault();
  dropzone.classList.add("dragging");
});

document.addEventListener("dragleave", (event) => {
  const dropzone = event.target.closest("[data-scan-drop-sku]");
  if (!dropzone) return;
  dropzone.classList.remove("dragging");
});

document.addEventListener("drop", async (event) => {
  const dropzone = event.target.closest("[data-scan-drop-sku]");
  if (!dropzone) return;
  event.preventDefault();
  dropzone.classList.remove("dragging");
  const file = event.dataTransfer.files && event.dataTransfer.files[0];
  if (!file) return;
  await uploadProductImageBySku(dropzone.dataset.scanDropSku, file).catch((error) => {
    scanResult.className = "scan-result not-found";
    scanResult.textContent = error.message;
  });
});
