package com.armoni.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CompoundButton
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : AppCompatActivity() {
    private lateinit var scanPanel: View
    private lateinit var servicePanel: View
    private lateinit var treatmentsPanel: View
    private lateinit var scanButton: Button
    private lateinit var disconnectButton: Button
    private lateinit var startTreatmentButton: Button
    private lateinit var finishTreatmentButton: Button
    private lateinit var selectTreatmentsButton: Button
    private lateinit var verifyLicenseButton: Button
    private lateinit var concludeTreatmentsButton: Button
    private lateinit var backToServiceButton: Button
    private lateinit var statusTextView: TextView
    private lateinit var deviceCountTextView: TextView
    private lateinit var espIdTextView: TextView
    private lateinit var infoTextView: TextView
    private lateinit var devicesListView: ListView
    private lateinit var progressBar: ProgressBar
    private lateinit var localAudioSwitch: Switch
    private lateinit var treatmentRows: List<Pair<Treatment, Switch>>
    private lateinit var nightModeSwitch: Switch

    private val mainHandler = Handler(Looper.getMainLooper())
    private val devices = mutableListOf<BluetoothDevice>()
    private val deviceLabels = mutableListOf<String>()
    private lateinit var devicesAdapter: ArrayAdapter<String>

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var gatt: BluetoothGatt? = null
    private var commandCharacteristic: BluetoothGattCharacteristic? = null
    private var espIdCharacteristic: BluetoothGattCharacteristic? = null
    private var infoCharacteristic: BluetoothGattCharacteristic? = null
    private var scanning = false
    private var connectedName: String? = null
    private var audioPlayer: TreatmentAudioPlayer? = null

    private val selectedTreatments = linkedSetOf<Treatment>()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (requiredPermissions().all { result[it] == true || hasPermission(it) }) {
            startScan()
        } else {
            setStatus("Permissoes de Bluetooth negadas.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        bluetoothAdapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        bindViews()
        bindActions()
        showScan()
        refreshDeviceCount()
        setStatus("Toque em buscar para encontrar seu Armoni.")
    }

    override fun onPause() {
        super.onPause()
        stopScan()
        stopHeartbeat()
    }

    override fun onResume() {
        super.onResume()
        if (gatt != null) startHeartbeat()
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun bindViews() {
        scanPanel = findViewById(R.id.scanPanel)
        servicePanel = findViewById(R.id.servicePanel)
        treatmentsPanel = findViewById(R.id.treatmentsPanel)
        scanButton = findViewById(R.id.scanButton)
        disconnectButton = findViewById(R.id.disconnectButton)
        startTreatmentButton = findViewById(R.id.startTreatmentButton)
        finishTreatmentButton = findViewById(R.id.finishTreatmentButton)
        selectTreatmentsButton = findViewById(R.id.selectTreatmentsButton)
        verifyLicenseButton = findViewById(R.id.verifyLicenseButton)
        concludeTreatmentsButton = findViewById(R.id.concludeTreatmentsButton)
        backToServiceButton = findViewById(R.id.backToServiceButton)
        statusTextView = findViewById(R.id.statusTextView)
        deviceCountTextView = findViewById(R.id.deviceCountTextView)
        espIdTextView = findViewById(R.id.espIdTextView)
        infoTextView = findViewById(R.id.infoTextView)
        devicesListView = findViewById(R.id.devicesListView)
        progressBar = findViewById(R.id.progressBar)
        localAudioSwitch = findViewById(R.id.localAudioSwitch)
        nightModeSwitch = findViewById(R.id.nightModeSwitch)

        devicesAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_2, android.R.id.text1, deviceLabels)
        devicesListView.adapter = devicesAdapter

        treatmentRows = Treatment.entries.map { treatment ->
            val viewId = resources.getIdentifier(treatment.viewId, "id", packageName)
            treatment to findViewById<Switch>(viewId)
        }
    }

    private fun bindActions() {
        scanButton.setOnClickListener {
            if (scanning) stopScan() else ensurePermissionsAndScan()
        }
        disconnectButton.setOnClickListener {
            disconnect()
            showScan()
        }
        devicesListView.onItemClickListener = AdapterView.OnItemClickListener { _, _, position, _ ->
            devices.getOrNull(position)?.let { confirmAndConnect(it) }
        }
        startTreatmentButton.setOnClickListener { sendCommand("IniciarTratamento") }
        finishTreatmentButton.setOnClickListener { sendCommand("FinalizarTratamento") }
        verifyLicenseButton.setOnClickListener { readEspId() }
        selectTreatmentsButton.setOnClickListener { showTreatments() }
        concludeTreatmentsButton.setOnClickListener {
            val names = selectedTreatments.map { it.commandName }
            val command = if (names.isEmpty()) {
                "Tratamentos Selecionados: Nenhum."
            } else {
                "Tratamentos Selecionados: ${names.joinToString(", ")}."
            }
            sendCommand(command)
            showService()
        }
        backToServiceButton.setOnClickListener { showService() }
        localAudioSwitch.setOnCheckedChangeListener { _: CompoundButton, checked ->
            if (checked) startLocalAudio() else stopLocalAudio()
        }
        nightModeSwitch.setOnCheckedChangeListener { _, checked ->
            sendCommand("ModoNoturno=$checked")
        }
        treatmentRows.forEach { (treatment, switch) ->
            switch.text = treatment.label
            switch.setOnCheckedChangeListener { _, checked ->
                if (checked) selectedTreatments.add(treatment) else selectedTreatments.remove(treatment)
                sendCommand("${treatment.commandName}=$checked")
                if (localAudioSwitch.isChecked) startLocalAudio()
            }
        }
    }

    private fun showScan() {
        scanPanel.visibility = View.VISIBLE
        servicePanel.visibility = View.GONE
        treatmentsPanel.visibility = View.GONE
    }

    private fun showService() {
        scanPanel.visibility = View.GONE
        servicePanel.visibility = View.VISIBLE
        treatmentsPanel.visibility = View.GONE
    }

    private fun showTreatments() {
        scanPanel.visibility = View.GONE
        servicePanel.visibility = View.GONE
        treatmentsPanel.visibility = View.VISIBLE
    }

    private fun ensurePermissionsAndScan() {
        val missing = requiredPermissions().filterNot { hasPermission(it) }
        if (missing.isEmpty()) startScan() else permissionLauncher.launch(missing.toTypedArray())
    }

    private fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            setStatus("Bluetooth nao disponivel neste aparelho.")
            return
        }
        if (!adapter.isEnabled) {
            setStatus("Ative o Bluetooth do aparelho e tente novamente.")
            return
        }

        devices.clear()
        deviceLabels.clear()
        devicesAdapter.notifyDataSetChanged()
        refreshDeviceCount()
        adapter.bluetoothLeScanner?.startScan(scanCallback)
        scanning = true
        progressBar.visibility = View.VISIBLE
        scanButton.text = getString(R.string.stop_scan)
        setStatus("Buscando dispositivos Armoni...")
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        if (!scanning) return
        bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        scanning = false
        progressBar.visibility = View.GONE
        scanButton.text = getString(R.string.start_scan)
        refreshDeviceCount()
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: return
            if (!name.contains("armoni", ignoreCase = true)) return
            if (devices.any { it.address == device.address }) return

            devices.add(device)
            deviceLabels.add("$name\n${device.address}")
            runOnUiThread {
                devicesAdapter.notifyDataSetChanged()
                refreshDeviceCount()
                setStatus("Dispositivo encontrado: $name")
            }
        }

        override fun onScanFailed(errorCode: Int) {
            runOnUiThread {
                stopScan()
                setStatus("Falha no scan BLE: codigo $errorCode")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun confirmAndConnect(device: BluetoothDevice) {
        val label = device.name ?: device.address
        AlertDialog.Builder(this)
            .setTitle("Conectar")
            .setMessage("Conectar ao [$label]?")
            .setPositiveButton("Conectar") { _, _ -> connect(device) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun connect(device: BluetoothDevice) {
        stopScan()
        disconnect(closeOnly = true)
        connectedName = device.name ?: device.address
        setStatus("Conectando a $connectedName...")
        progressBar.visibility = View.VISIBLE
        gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(this, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(this, false, gattCallback)
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                runOnUiThread { handleDisconnected("Falha na conexao: status $status") }
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    runOnUiThread { setStatus("Conectado. Descobrindo servicos...") }
                    gatt.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> runOnUiThread { handleDisconnected("Dispositivo desconectado.") }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                runOnUiThread { setStatus("Erro ao descobrir servicos BLE: $status") }
                return
            }
            commandCharacteristic = gatt.findCharacteristic(UUID_COMMANDS)
            espIdCharacteristic = gatt.findCharacteristic(UUID_ESP_ID)
            infoCharacteristic = gatt.findCharacteristic(UUID_INFO)
            enableNotifications(gatt, infoCharacteristic)
            runOnUiThread {
                progressBar.visibility = View.GONE
                showService()
                setStatus("Conectado a ${connectedName ?: "Armoni"}.")
                updateCharacteristicStatus()
                startHeartbeat()
                readEspId()
                readInfo()
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) processBleValue(characteristic.uuid, characteristic.value)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            processBleValue(characteristic.uuid, characteristic.value)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                runOnUiThread { setStatus("Falha ao enviar comando: $status") }
            }
        }
    }

    private fun BluetoothGatt.findCharacteristic(uuid: UUID): BluetoothGattCharacteristic? {
        services.forEach { service ->
            service.characteristics.firstOrNull { it.uuid == uuid }?.let { return it }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun enableNotifications(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic?) {
        if (characteristic == null) return
        val canNotify = characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
        if (!canNotify) return
        gatt.setCharacteristicNotification(characteristic, true)
        val descriptor = characteristic.getDescriptor(UUID_CLIENT_CONFIG) ?: return
        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        gatt.writeDescriptor(descriptor)
    }

    private fun processBleValue(uuid: UUID, value: ByteArray?) {
        val text = value?.toString(Charsets.UTF_8).orEmpty()
        runOnUiThread {
            when (uuid) {
                UUID_ESP_ID -> {
                    espIdTextView.text = getString(R.string.esp_id_value, text)
                    updateLicense(text)
                }
                UUID_INFO -> infoTextView.text = getString(R.string.info_value, text)
                else -> infoTextView.text = getString(R.string.info_value, text)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendCommand(command: String, showToast: Boolean = true) {
        val characteristic = commandCharacteristic
        val currentGatt = gatt
        if (characteristic == null || currentGatt == null) {
            if (showToast) setStatus("Caracteristica de comandos nao encontrada.")
            return
        }
        characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        characteristic.value = command.toByteArray(Charsets.UTF_8)
        val accepted = currentGatt.writeCharacteristic(characteristic)
        if (showToast) {
            setStatus(if (accepted) "Enviado: $command" else "Comando recusado pela pilha BLE.")
        }
        mainHandler.postDelayed({ readInfo() }, 150)
    }

    @SuppressLint("MissingPermission")
    private fun readEspId() {
        val characteristic = espIdCharacteristic ?: run {
            setStatus("Caracteristica ESP-ID nao encontrada.")
            return
        }
        gatt?.readCharacteristic(characteristic)
    }

    @SuppressLint("MissingPermission")
    private fun readInfo() {
        val characteristic = infoCharacteristic ?: return
        gatt?.readCharacteristic(characteristic)
    }

    private fun updateLicense(espId: String) {
        val date = SimpleDateFormat("dd/MM/yy", Locale("pt", "BR")).format(Date())
        val time = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date())
        val expiration = "01/08/2026"
        infoTextView.text = getString(R.string.license_update, espId, date, time, expiration)
        sendCommand("Data atual: $date", showToast = false)
        mainHandler.postDelayed({ sendCommand("Hora Atual: $time", showToast = false) }, 500)
        mainHandler.postDelayed({ sendCommand("Data Expiracao: $expiration", showToast = false) }, 1000)
    }

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            sendCommand("Estou aqui", showToast = false)
            mainHandler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    private fun startHeartbeat() {
        stopHeartbeat()
        mainHandler.post(heartbeatRunnable)
    }

    private fun stopHeartbeat() {
        mainHandler.removeCallbacks(heartbeatRunnable)
    }

    private fun startLocalAudio() {
        stopLocalAudio()
        audioPlayer = TreatmentAudioPlayer(currentFrequencies()).also { it.start() }
    }

    private fun stopLocalAudio() {
        audioPlayer?.stop()
        audioPlayer = null
    }

    private fun currentFrequencies(): DoubleArray {
        val values = selectedTreatments.flatMap { it.frequencies.asIterable() }.distinct()
        return if (values.isEmpty()) doubleArrayOf(432.0) else values.toDoubleArray()
    }

    private fun updateCharacteristicStatus() {
        val command = if (commandCharacteristic != null) "OK" else "nao encontrada"
        val esp = if (espIdCharacteristic != null) "OK" else "nao encontrada"
        val info = if (infoCharacteristic != null) "OK" else "nao encontrada"
        infoTextView.text = getString(R.string.characteristics_status, command, esp, info)
    }

    private fun refreshDeviceCount() {
        deviceCountTextView.text = resources.getQuantityString(R.plurals.device_count, devices.size, devices.size)
    }

    private fun handleDisconnected(message: String) {
        progressBar.visibility = View.GONE
        setStatus(message)
        disconnect(closeOnly = true)
        showScan()
    }

    @SuppressLint("MissingPermission")
    private fun disconnect(closeOnly: Boolean = false) {
        stopHeartbeat()
        stopLocalAudio()
        if (::localAudioSwitch.isInitialized) localAudioSwitch.isChecked = false
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        commandCharacteristic = null
        espIdCharacteristic = null
        infoCharacteristic = null
        if (!closeOnly) {
            connectedName = null
            setStatus("Desconectado.")
        }
    }

    private fun setStatus(message: String) {
        statusTextView.text = message
    }

    private class TreatmentAudioPlayer(private val frequencies: DoubleArray) {
        @Volatile private var running = false
        private var thread: Thread? = null
        private var audioTrack: AudioTrack? = null

        fun start() {
            running = true
            thread = Thread {
                val minBuffer = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(SAMPLE_RATE / 2)
                val track = AudioTrack(
                    AudioManager.STREAM_MUSIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer,
                    AudioTrack.MODE_STREAM
                )
                audioTrack = track
                val samples = ShortArray(1024)
                var frame = 0L
                try {
                    track.play()
                    while (running) {
                        for (i in samples.indices) {
                            var mixed = 0.0
                            frequencies.forEach { freq ->
                                mixed += sin(2.0 * PI * freq * (frame + i) / SAMPLE_RATE)
                            }
                            val normalized = mixed / frequencies.size.coerceAtLeast(1)
                            samples[i] = (normalized * 0.45 * Short.MAX_VALUE).roundToInt().toShort()
                        }
                        frame += samples.size
                        track.write(samples, 0, samples.size)
                    }
                } finally {
                    runCatching { track.stop() }
                    track.release()
                    audioTrack = null
                }
            }.apply {
                name = "armoni-audio"
                isDaemon = true
                start()
            }
        }

        fun stop() {
            running = false
            runCatching { audioTrack?.pause() }
            thread?.join(500)
            thread = null
        }
    }

    private enum class Treatment(
        val label: String,
        val commandName: String,
        val viewId: String,
        val frequencies: DoubleArray
    ) {
        IMPLOSAO("Implosao", "Implosao", "implosaoSwitch", doubleArrayOf(110.0, 220.0, 330.0)),
        CIRCUITOS("Circuitos Miofaciais", "Circuitos Miofaciais", "circuitosSwitch", doubleArrayOf(150.0, 300.0, 600.0)),
        SOLFEGGIO("Solfeggio", "Solfeggio", "solfeggioSwitch", doubleArrayOf(174.0, 285.0, 396.0, 417.0, 528.0, 639.0, 741.0, 852.0, 963.0)),
        SCHUMANN("Schumann", "Schumann", "schumannSwitch", doubleArrayOf(31.32, 28.6, 20.8, 27.3, 33.8)),
        FIGADO("Figado", "Figado", "figadoSwitch", doubleArrayOf(196.0, 392.0, 784.0)),
        ESTOMAGO("Estomago", "Estomago", "estomagoSwitch", doubleArrayOf(207.65, 415.30, 830.61)),
        CORACAO("Coracao", "Coracao", "coracaoSwitch", doubleArrayOf(261.63, 523.25, 1046.50)),
        INTESTINO_GROSSO("Intestino Grosso", "Intestino Grosso", "intestinoGrossoSwitch", doubleArrayOf(246.94, 493.88, 987.77)),
        VESICULA("Vesicula Biliar", "Vesicula Biliar", "vesiculaSwitch", doubleArrayOf(233.08, 466.16, 932.33)),
        RINS("Rins", "Rins", "rinsSwitch", doubleArrayOf(174.61, 349.23, 698.46)),
        BEXIGA("Bexiga", "Bexiga", "bexigaSwitch", doubleArrayOf(185.0, 369.99, 739.99)),
        BACO("Baco", "Baco", "bacoSwitch", doubleArrayOf(277.18, 554.37, 1108.73)),
        INTESTINO_DELGADO("Intestino Delgado", "Intestino Delgado", "intestinoDelgadoSwitch", doubleArrayOf(220.0, 440.0, 880.0)),
        PULMAO("Pulmao", "Pulmao", "pulmaoSwitch", doubleArrayOf(329.63, 659.25, 1318.51))
    }

    companion object {
        private val UUID_COMMANDS: UUID = UUID.fromString("12345678-1234-5678-1234-56789abcdef0")
        private val UUID_ESP_ID: UUID = UUID.fromString("12345678-1234-5678-1234-56789abcdef1")
        private val UUID_INFO: UUID = UUID.fromString("12345678-1234-5678-1234-56789abcdef2")
        private val UUID_CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val HEARTBEAT_MS = 2_000L
        private const val SAMPLE_RATE = 44_100
    }
}
