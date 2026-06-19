package br.com.tccbruna.leitor

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.textfield.TextInputEditText
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {
    private lateinit var codeInput: TextInputEditText
    private lateinit var resultText: TextView
    private lateinit var lastReadText: TextView
    private lateinit var readerScreen: LinearLayout
    private lateinit var uploadScreen: LinearLayout
    private lateinit var orderPanel: LinearLayout
    private lateinit var orderTitleText: TextView
    private lateinit var orderSkuText: TextView
    private lateinit var orderProductText: TextView
    private lateinit var productImageStatusText: TextView
    private lateinit var orderCheckedStatusText: TextView
    private lateinit var checkButton: Button
    private lateinit var insertImageButton: Button
    private lateinit var scanLauncher: ActivityResultLauncher<ScanOptions>
    private lateinit var imagePickerLauncher: ActivityResultLauncher<String>
    private lateinit var cameraImageLauncher: ActivityResultLauncher<Uri>
    private lateinit var labelsPdfLauncher: ActivityResultLauncher<String>
    private lateinit var guidePdfLauncher: ActivityResultLauncher<String>

    private var currentOrderId: Int? = null
    private var currentProductSku: String? = null
    private var pendingCameraImageUri: Uri? = null
    private var labelsPdfUri: Uri? = null
    private var guidePdfUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        codeInput = findViewById(R.id.codeInput)
        resultText = findViewById(R.id.resultText)
        lastReadText = findViewById(R.id.lastReadText)
        readerScreen = findViewById(R.id.readerScreen)
        uploadScreen = findViewById(R.id.uploadScreen)
        orderPanel = findViewById(R.id.orderPanel)
        orderTitleText = findViewById(R.id.orderTitleText)
        orderSkuText = findViewById(R.id.orderSkuText)
        orderProductText = findViewById(R.id.orderProductText)
        productImageStatusText = findViewById(R.id.productImageStatusText)
        orderCheckedStatusText = findViewById(R.id.orderCheckedStatusText)
        checkButton = findViewById(R.id.checkButton)
        insertImageButton = findViewById(R.id.insertImageButton)

        scanLauncher = registerForActivityResult(ScanContract()) { result ->
            val value = result.contents?.trim().orEmpty()
            if (value.isBlank()) {
                showMessage("Leitura cancelada ou nenhum código encontrado.")
                return@registerForActivityResult
            }

            codeInput.setText(value)
            lastReadText.text = "Último código lido:\n$value"
            vibrateOnRead()
            consultCode(value)
        }

        imagePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) {
                showMessage("Seleção de imagem cancelada.")
                return@registerForActivityResult
            }
            uploadImageForCurrentSku(uri)
        }

        cameraImageLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            val uri = pendingCameraImageUri
            if (!saved || uri == null) {
                showMessage("Captura de foto cancelada.")
                return@registerForActivityResult
            }
            uploadImageForCurrentSku(uri)
        }

        labelsPdfLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@registerForActivityResult
            labelsPdfUri = uri
            findViewById<TextView>(R.id.labelsFileText).text = "Etiquetas selecionadas"
        }

        guidePdfLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@registerForActivityResult
            guidePdfUri = uri
            findViewById<TextView>(R.id.guideFileText).text = "Guia selecionada"
        }

        findViewById<Button>(R.id.menuButton).apply {
            text = "☰"
            setOnClickListener { showMainMenu() }
        }
        findViewById<Button>(R.id.consultButton).setOnClickListener { consultTypedCode() }
        findViewById<Button>(R.id.readQrButton).setOnClickListener { openScanner("Aponte para o QRCode") }
        findViewById<Button>(R.id.readBarcodeButton).setOnClickListener { openScanner("Aponte para o código de barras") }
        checkButton.setOnClickListener { markCurrentOrderChecked() }
        insertImageButton.setOnClickListener { showImageSourceDialog() }
        findViewById<Button>(R.id.selectLabelsButton).setOnClickListener { labelsPdfLauncher.launch("application/pdf") }
        findViewById<Button>(R.id.selectGuideButton).setOnClickListener { guidePdfLauncher.launch("application/pdf") }
        findViewById<Button>(R.id.sendUploadButton).setOnClickListener { uploadBatchFromApp() }

        codeInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                consultTypedCode()
                true
            } else {
                false
            }
        }

        showMessage("Configure o IP da API no botão de menu, se necessário.")
    }

    private fun showMainMenu() {
        AlertDialog.Builder(this)
            .setTitle("Menu")
            .setItems(arrayOf("✓ Leitor de conferência", "⇧ Upload de etiquetas/guias", "⚙ Configuração")) { _, which ->
                when (which) {
                    0 -> showReaderScreen()
                    1 -> showUploadScreen()
                    2 -> showSettingsDialog()
                }
            }
            .show()
    }

    private fun showReaderScreen() {
        readerScreen.visibility = android.view.View.VISIBLE
        uploadScreen.visibility = android.view.View.GONE
    }

    private fun showUploadScreen() {
        readerScreen.visibility = android.view.View.GONE
        uploadScreen.visibility = android.view.View.VISIBLE
    }

    private fun consultTypedCode() {
        val code = codeInput.text?.toString()?.trim().orEmpty()
        if (code.isBlank()) {
            showMessage("Digite ou leia um código primeiro.")
            return
        }
        lastReadText.text = "Último código lido:\n$code"
        consultCode(code)
    }

    private fun consultCode(code: String) {
        orderPanel.visibility = android.view.View.GONE
        currentOrderId = null
        currentProductSku = null
        showMessage("Consultando API...")

        Thread {
            try {
                val settings = ApiSettings.load(this)
                val latestBatch = JSONObject(httpGet(settings.urlFor(settings.latestBatchEndpoint)))
                val batchId = latestBatch.optInt("id", 0)
                val encodedCode = URLEncoder.encode(code, "UTF-8")
                val scanPath = settings.scanEndpoint
                    .replace("{batch_id}", batchId.toString())
                    .replace("{code}", encodedCode)
                val scan = JSONObject(httpGet(settings.urlFor(scanPath)))

                if (!scan.optBoolean("found")) {
                    runOnUiThread {
                        orderPanel.visibility = android.view.View.GONE
                        showMessage(scan.optString("message", "Código não encontrado neste lote."))
                    }
                    return@Thread
                }

                val order = scan.getJSONObject("order")
                val firstSku = firstSkuFrom(order.optString("sku", ""))
                val product = if (firstSku.isNotBlank()) {
                    val productPath = settings.productScanEndpoint.replace("{sku}", URLEncoder.encode(firstSku, "UTF-8"))
                    JSONObject(httpPost(settings.urlFor(productPath)))
                } else {
                    null
                }
                val hasImage = hasValidImagePath(product)
                val alreadyChecked = order.optBoolean("checked", false)

                runOnUiThread {
                    currentOrderId = order.getInt("id")
                    currentProductSku = firstSku.ifBlank { null }
                    orderTitleText.text = "Pedido encontrado: ${order.optString("order_id", "-")}"
                    orderSkuText.text = "SKU: ${order.optString("sku", "-")} | Qtd: ${order.optInt("quantity", 1)}"
                    orderProductText.text = order.optString("product_name", "Produto não identificado pelo parser")
                    productImageStatusText.text = if (firstSku.isBlank()) {
                        "SKU não identificado para imagem."
                    } else if (hasImage) {
                        "Imagem já cadastrada para este SKU."
                    } else {
                        "Produto sem imagem cadastrada."
                    }
                    insertImageButton.visibility = if (firstSku.isNotBlank() && !hasImage) {
                        android.view.View.VISIBLE
                    } else {
                        android.view.View.GONE
                    }
                    checkButton.visibility = if (alreadyChecked) {
                        android.view.View.GONE
                    } else {
                        android.view.View.VISIBLE
                    }
                    orderCheckedStatusText.visibility = if (alreadyChecked) {
                        android.view.View.VISIBLE
                    } else {
                        android.view.View.GONE
                    }
                    orderPanel.visibility = android.view.View.VISIBLE
                    showMessage(scan.optString("message", "Pedido encontrado."))
                }
            } catch (error: Exception) {
                runOnUiThread {
                    orderPanel.visibility = android.view.View.GONE
                    showMessage("Erro na consulta: ${error.message ?: "erro desconhecido"}")
                }
            }
        }.start()
    }

    private fun markCurrentOrderChecked() {
        val orderId = currentOrderId
        if (orderId == null) {
            showMessage("Nenhum pedido selecionado.")
            return
        }
        showMessage("Marcando pedido como conferido...")

        Thread {
            try {
                val settings = ApiSettings.load(this)
                val checkPath = settings.checkEndpoint.replace("{order_id}", orderId.toString())
                httpPatch(settings.urlFor(checkPath))
                runOnUiThread {
                    orderPanel.visibility = android.view.View.GONE
                    currentOrderId = null
                    currentProductSku = null
                    codeInput.setText("")
                    showMessage("Pedido marcado como conferido.")
                    vibrateOnRead()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    showMessage("Erro ao marcar OK: ${error.message ?: "erro desconhecido"}")
                }
            }
        }.start()
    }

    private fun openScanner(prompt: String) {
        val options = ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.ALL_CODE_TYPES)
            .setPrompt(prompt)
            .setCameraId(0)
            .setBeepEnabled(true)
            .setBarcodeImageEnabled(false)
            .setOrientationLocked(false)

        showMessage("Abrindo leitor...")
        scanLauncher.launch(options)
    }

    private fun showImageSourceDialog() {
        if (currentProductSku.isNullOrBlank()) {
            showMessage("Nenhum SKU selecionado para imagem.")
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Inserir imagem")
            .setItems(arrayOf("Tirar foto", "Escolher da galeria")) { _, which ->
                when (which) {
                    0 -> takeProductPhoto()
                    1 -> imagePickerLauncher.launch("image/*")
                }
            }
            .show()
    }

    private fun takeProductPhoto() {
        val imageDir = File(cacheDir, "images").apply { mkdirs() }
        val imageFile = File(imageDir, "produto-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", imageFile)
        pendingCameraImageUri = uri
        cameraImageLauncher.launch(uri)
    }

    private fun showSettingsDialog() {
        val settings = ApiSettings.load(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 16, 42, 0)
        }

        val baseUrlInput = settingsInput("IP/base da API", settings.baseUrl)
        val latestInput = settingsInput("Endpoint lote atual", settings.latestBatchEndpoint)
        val scanInput = settingsInput("Endpoint consulta", settings.scanEndpoint)
        val checkInput = settingsInput("Endpoint OK", settings.checkEndpoint)
        val productScanInput = settingsInput("Endpoint produto por SKU", settings.productScanEndpoint)
        val productImageInput = settingsInput("Endpoint imagem por SKU", settings.productImageEndpoint)
        val autoConfigButton = Button(this).apply {
            text = "Configuração automática"
            setOnClickListener { showApiDiscoveryDialog(baseUrlInput) }
        }

        container.addView(autoConfigButton)
        container.addView(baseUrlInput)
        container.addView(latestInput)
        container.addView(scanInput)
        container.addView(checkInput)
        container.addView(productScanInput)
        container.addView(productImageInput)

        AlertDialog.Builder(this)
            .setTitle("Configuração da API")
            .setView(container)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Salvar") { _, _ ->
                ApiSettings(
                    baseUrl = baseUrlInput.text.toString(),
                    latestBatchEndpoint = latestInput.text.toString(),
                    scanEndpoint = scanInput.text.toString(),
                    checkEndpoint = checkInput.text.toString(),
                    productScanEndpoint = productScanInput.text.toString(),
                    productImageEndpoint = productImageInput.text.toString(),
                ).save(this)
                showMessage("Configuração salva.")
            }
            .show()
    }

    private fun showApiDiscoveryDialog(baseUrlInput: EditText? = null) {
        val statusText = TextView(this).apply {
            text = "Preparando busca na rede local..."
            setPadding(0, 0, 0, 12)
        }
        val spinner = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.VISIBLE
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 254
            progress = 0
            visibility = View.VISIBLE
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 20, 42, 0)
            addView(statusText)
            addView(spinner)
            addView(progressBar)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Busca automática da API")
            .setView(container)
            .setNegativeButton("Fechar", null)
            .create()

        dialog.setOnShowListener {
            discoverApiBaseUrl(
                onProgress = { done, total, currentIp ->
                    runOnUiThread {
                        progressBar.max = total
                        progressBar.progress = done
                        statusText.text = "Buscando API em $currentIp\n$done de $total IPs testados."
                    }
                },
                onResult = { discoveredUrl ->
                    runOnUiThread {
                        spinner.visibility = View.GONE
                        progressBar.progress = progressBar.max
                        if (discoveredUrl == null) {
                            statusText.text = "Falha: API não encontrada na rede local.\nVerifique se o servidor está ligado, na mesma rede e com a porta 8000 liberada."
                            showMessage("Busca automática não encontrou a API.")
                        } else {
                            val current = ApiSettings.load(this)
                            current.copy(baseUrl = discoveredUrl).save(this)
                            baseUrlInput?.setText(discoveredUrl)
                            statusText.text = "Sucesso: API encontrada em\n$discoveredUrl"
                            showMessage("API configurada automaticamente: $discoveredUrl")
                        }
                    }
                }
            )
        }
        dialog.show()
    }

    private fun discoverApiBaseUrl(
        onProgress: (done: Int, total: Int, currentIp: String) -> Unit,
        onResult: (String?) -> Unit,
    ) {
        Thread {
            val localIp = findLocalIpv4()
            if (localIp.isNullOrBlank()) {
                onResult(null)
                return@Thread
            }

            val prefix = localIp.substringBeforeLast('.', missingDelimiterValue = "")
            if (prefix.isBlank()) {
                onResult(null)
                return@Thread
            }

            val total = 254
            val done = AtomicInteger(0)
            val found = AtomicBoolean(false)
            val executor = Executors.newFixedThreadPool(32)

            for (host in 1..254) {
                val ip = "$prefix.$host"
                executor.execute {
                    if (!found.get()) {
                        val candidate = "http://$ip:8000"
                        if (isApiReachable(candidate) && found.compareAndSet(false, true)) {
                            onResult(candidate)
                        }
                    }
                    onProgress(done.incrementAndGet(), total, ip)
                }
            }

            executor.shutdown()
            executor.awaitTermination(20, TimeUnit.SECONDS)
            if (!found.get()) {
                onResult(null)
            }
        }.start()
    }

    private fun findLocalIpv4(): String? {
        val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
        for (networkInterface in interfaces) {
            if (!networkInterface.isUp || networkInterface.isLoopback) continue
            val addresses = Collections.list(networkInterface.inetAddresses)
            for (address in addresses) {
                if (address is Inet4Address && !address.isLoopbackAddress) {
                    val ip = address.hostAddress ?: continue
                    if (!ip.startsWith("127.")) return ip
                }
            }
        }
        return null
    }

    private fun isApiReachable(baseUrl: String): Boolean {
        return try {
            val connection = URL("$baseUrl/api/queue/current").openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 350
            connection.readTimeout = 700
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            connection.disconnect()
            status in 200..299
        } catch (_: Exception) {
            false
        }
    }

    private fun settingsInput(hint: String, value: String): EditText {
        return EditText(this).apply {
            this.hint = hint
            setText(value)
            setSingleLine(true)
        }
    }

    private fun httpGet(url: String): String {
        return httpRequest(url, "GET")
    }

    private fun httpPatch(url: String): String {
        return httpRequest(url, "PATCH")
    }

    private fun httpPost(url: String): String {
        return httpRequest(url, "POST")
    }

    private fun httpRequest(url: String, method: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 8000
        connection.readTimeout = 10000
        connection.setRequestProperty("Accept", "application/json")

        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { reader ->
            reader.readText()
        }
        connection.disconnect()

        if (status !in 200..299) {
            throw IllegalStateException(body.ifBlank { "HTTP $status" })
        }
        return body
    }

    private fun uploadImageForCurrentSku(uri: Uri) {
        val sku = currentProductSku
        if (sku.isNullOrBlank()) {
            showMessage("Nenhum SKU selecionado para imagem.")
            return
        }
        showMessage("Enviando imagem...")

        Thread {
            try {
                val settings = ApiSettings.load(this)
                val encodedSku = URLEncoder.encode(sku, "UTF-8")
                val imagePath = settings.productImageEndpoint.replace("{sku}", encodedSku)
                httpUploadImage(settings.urlFor(imagePath), uri)
                runOnUiThread {
                    productImageStatusText.text = "Imagem cadastrada para este SKU."
                    insertImageButton.visibility = android.view.View.GONE
                    showMessage("Imagem do produto enviada.")
                    vibrateOnRead()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    showMessage("Erro ao enviar imagem: ${error.message ?: "erro desconhecido"}")
                }
            }
        }.start()
    }

    private fun httpUploadImage(url: String, uri: Uri): String {
        val boundary = "----LeitorConferencia${UUID.randomUUID()}"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 10000
        connection.readTimeout = 20000
        connection.doOutput = true
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

        val mimeType = contentResolver.getType(uri) ?: "image/jpeg"
        val extension = when (mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }

        DataOutputStream(connection.outputStream).use { output ->
            output.writeBytes("--$boundary\r\n")
            output.writeBytes("Content-Disposition: form-data; name=\"image\"; filename=\"produto.$extension\"\r\n")
            output.writeBytes("Content-Type: $mimeType\r\n\r\n")
            contentResolver.openInputStream(uri)?.use { input ->
                input.copyTo(output)
            } ?: throw IllegalStateException("Não foi possível abrir a imagem")
            output.writeBytes("\r\n--$boundary--\r\n")
            output.flush()
        }

        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { reader -> reader.readText() }
        connection.disconnect()
        if (status !in 200..299) {
            throw IllegalStateException(body.ifBlank { "HTTP $status" })
        }
        return body
    }

    private fun uploadBatchFromApp() {
        val labelsUri = labelsPdfUri
        val guideUri = guidePdfUri
        if (labelsUri == null || guideUri == null) {
            findViewById<TextView>(R.id.uploadStatusText).text = "Selecione as etiquetas e a guia antes de enviar."
            return
        }
        findViewById<TextView>(R.id.uploadStatusText).text = "Enviando PDFs e processando..."

        Thread {
            try {
                val settings = ApiSettings.load(this)
                val response = httpUploadBatch(settings.urlFor("/api/batches"), labelsUri, guideUri)
                val json = JSONObject(response)
                runOnUiThread {
                    findViewById<TextView>(R.id.uploadStatusText).text =
                        "Upload concluído. Etiquetas: ${json.optInt("label_count")} | Guia: ${json.optInt("guide_count")} | Erros: ${json.optInt("error_count")}"
                    showReaderScreen()
                    showMessage("Fila atualizada com o novo upload.")
                }
            } catch (error: Exception) {
                runOnUiThread {
                    findViewById<TextView>(R.id.uploadStatusText).text = "Erro no upload: ${error.message ?: "erro desconhecido"}"
                }
            }
        }.start()
    }

    private fun httpUploadBatch(url: String, labelsUri: Uri, guideUri: Uri): String {
        val boundary = "----LeitorConferencia${UUID.randomUUID()}"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 10000
        connection.readTimeout = 60000
        connection.doOutput = true
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

        DataOutputStream(connection.outputStream).use { output ->
            writeMultipartFile(output, boundary, "shipping_labels", "etiquetas.pdf", "application/pdf", labelsUri)
            writeMultipartFile(output, boundary, "remittance_guide", "guia.pdf", "application/pdf", guideUri)
            output.writeBytes("--$boundary--\r\n")
            output.flush()
        }

        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { reader -> reader.readText() }
        connection.disconnect()
        if (status !in 200..299) {
            throw IllegalStateException(body.ifBlank { "HTTP $status" })
        }
        return body
    }

    private fun writeMultipartFile(
        output: DataOutputStream,
        boundary: String,
        fieldName: String,
        filename: String,
        mimeType: String,
        uri: Uri,
    ) {
        output.writeBytes("--$boundary\r\n")
        output.writeBytes("Content-Disposition: form-data; name=\"$fieldName\"; filename=\"$filename\"\r\n")
        output.writeBytes("Content-Type: $mimeType\r\n\r\n")
        contentResolver.openInputStream(uri)?.use { input ->
            input.copyTo(output)
        } ?: throw IllegalStateException("Não foi possível abrir $filename")
        output.writeBytes("\r\n")
    }

    private fun firstSkuFrom(value: String): String {
        return value.split(",").map { it.trim() }.firstOrNull { it.isNotBlank() } ?: ""
    }

    private fun hasValidImagePath(product: JSONObject?): Boolean {
        if (product == null || product.isNull("image_path")) return false
        val value = product.optString("image_path", "").trim()
        return value.isNotBlank() && value.lowercase() != "null" && value != "-"
    }

    private fun vibrateOnRead() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(120)
        }
    }

    private fun showMessage(message: String) {
        resultText.text = message
    }
}

data class ApiSettings(
    val baseUrl: String,
    val latestBatchEndpoint: String,
    val scanEndpoint: String,
    val checkEndpoint: String,
    val productScanEndpoint: String,
    val productImageEndpoint: String,
) {
    fun urlFor(endpoint: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanEndpoint = endpoint.trim().let { if (it.startsWith("/")) it else "/$it" }
        return cleanBase + cleanEndpoint
    }

    fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("baseUrl", baseUrl.trim())
            .putString("latestBatchEndpoint", latestBatchEndpoint.trim())
            .putString("scanEndpoint", scanEndpoint.trim())
            .putString("checkEndpoint", checkEndpoint.trim())
            .putString("productScanEndpoint", productScanEndpoint.trim())
            .putString("productImageEndpoint", productImageEndpoint.trim())
            .apply()
    }

    companion object {
        private const val PREFS = "api_settings"

        fun load(context: Context): ApiSettings {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val latest = prefs.getString("latestBatchEndpoint", "/api/queue/current") ?: "/api/queue/current"
            val scan = prefs.getString("scanEndpoint", "/api/queue/scan/{code}") ?: "/api/queue/scan/{code}"
            return ApiSettings(
                baseUrl = prefs.getString("baseUrl", "http://192.168.0.199:8000") ?: "http://192.168.0.199:8000",
                latestBatchEndpoint = if (latest == "/api/batches/latest") "/api/queue/current" else latest,
                scanEndpoint = if (scan == "/api/batches/{batch_id}/scan/{code}") "/api/queue/scan/{code}" else scan,
                checkEndpoint = prefs.getString("checkEndpoint", "/api/orders/{order_id}/check") ?: "/api/orders/{order_id}/check",
                productScanEndpoint = prefs.getString("productScanEndpoint", "/api/products/scan/{sku}") ?: "/api/products/scan/{sku}",
                productImageEndpoint = prefs.getString("productImageEndpoint", "/api/product-images/sku/{sku}") ?: "/api/product-images/sku/{sku}",
            )
        }
    }
}
