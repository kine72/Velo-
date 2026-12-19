package fr.vb.velo

import android.Manifest
import android.app.Activity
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
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.UUID

class MainActivity : Activity() {

    private enum class Role(val label: String) { HR("Ceinture cardio"), CAD("Capteur cadence") }

    private companion object {
        val HR_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CSC_SERVICE: UUID = UUID.fromString("00001816-0000-1000-8000-00805f9b34fb")
        val CSC_MEASUREMENT: UUID = UUID.fromString("00002a5b-0000-1000-8000-00805f9b34fb")
        val CCC_DESCRIPTOR: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val PERMISSION_REQUEST = 41
        const val SCAN_TIMEOUT_MS = 30_000L
        const val RECONNECT_DELAY_MS = 2_000L
    }

    private lateinit var bpmView: TextView
    private lateinit var rpmView: TextView
    private lateinit var hrStatus: TextView
    private lateinit var cadStatus: TextView
    private lateinit var info: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter? by lazy {
        (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    }
    private val scanner get() = adapter?.bluetoothLeScanner

    private val gatts = mutableMapOf<Role, BluetoothGatt>()
    private val claimedAddresses = mutableMapOf<Role, String>()
    private val cadence = CadenceCalculator()
    private val seenDevices = linkedMapOf<String, String>()
    private var scanning = false
    private var active = false

    // ---------------------------------------------------------------- UI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(32, 48, 32, 32)
            setBackgroundColor(Color.BLACK)
        }
        bpmView = bigValue(Color.rgb(255, 80, 80))
        rpmView = bigValue(Color.rgb(90, 200, 255))
        hrStatus = smallText()
        cadStatus = smallText()
        info = smallText().apply { textSize = 12f; setTextColor(Color.GRAY) }

        root.addView(label("FRÉQUENCE CARDIAQUE"))
        root.addView(bpmView)
        root.addView(hrStatus)
        root.addView(label("CADENCE"))
        root.addView(rpmView)
        root.addView(cadStatus)
        root.addView(Button(this).apply {
            text = "Connecter les capteurs"
            setOnClickListener { requestBlePermissions() }
        })
        root.addView(Button(this).apply {
            text = "Autoriser la fenêtre flottante"
            setOnClickListener { requestOverlay() }
        })
        root.addView(info)
        setContentView(root)

        renderBpm(null)
        renderRpm()
        setStatus(Role.HR, "non connectée")
        setStatus(Role.CAD, "non connecté")
        info.text = "Garmin HRM 200 + Magene S3+ (mode cadence).\n" +
            "Sur la montre, connecte ces capteurs en ANT+ uniquement, sinon la tablette ne les verra pas."
    }

    private fun bigValue(color: Int) = TextView(this).apply {
        textSize = 72f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        gravity = Gravity.CENTER
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(Color.LTGRAY)
        gravity = Gravity.CENTER
        setPadding(0, 24, 0, 0)
    }

    private fun smallText() = TextView(this).apply {
        textSize = 14f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(0, 0, 0, 12)
    }

    private fun renderBpm(bpm: Int?) {
        bpmView.text = if (bpm == null || bpm == 0) "--" else "$bpm"
    }

    private fun renderRpm() {
        val rpm = cadence.currentRpm(SystemClock.elapsedRealtime())
        rpmView.text = if (gatts[Role.CAD] == null) "--" else "$rpm"
    }

    private fun setStatus(role: Role, text: String) {
        val view = if (role == Role.HR) hrStatus else cadStatus
        view.text = "${role.label} : $text"
    }

    private val ticker = object : Runnable {
        override fun run() {
            renderRpm()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        active = true
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    // ---------------------------------------------------------------- Autorisations

    private fun requestBlePermissions() {
        if (hasBlePermissions()) startScan() else {
            val requested = if (Build.VERSION.SDK_INT >= 31)
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            requestPermissions(requested, PERMISSION_REQUEST)
        }
    }

    private fun hasBlePermissions(): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST) {
            if (hasBlePermissions()) startScan() else info.text = "Autorisation Bluetooth nécessaire."
        }
    }

    // ---------------------------------------------------------------- Scan

    @Suppress("MissingPermission")
    private fun startScan() {
        if (adapter?.isEnabled != true) {
            info.text = "Active le Bluetooth de la tablette puis relance."
            return
        }
        if (scanning) return
        if (Role.values().all { gatts.containsKey(it) }) {
            info.text = "Les deux capteurs sont déjà connectés."
            return
        }
        synchronized(seenDevices) { seenDevices.clear() }
        Role.values().filterNot { gatts.containsKey(it) }.forEach {
            setStatus(it, "recherche…")
        }
        info.text = "Recherche… Humidifie la ceinture et fais tourner les pédales pour réveiller le S3+."
        scanning = true
        scanner?.startScan(
            emptyList(),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
            scanCallback
        )
        handler.postDelayed(scanTimeout, SCAN_TIMEOUT_MS)
    }

    @Suppress("MissingPermission")
    private fun stopScan() {
        if (!scanning) return
        scanning = false
        handler.removeCallbacks(scanTimeout)
        try { scanner?.stopScan(scanCallback) } catch (_: SecurityException) { }
    }

    private val scanTimeout = Runnable {
        stopScan()
        Role.values().filterNot { gatts.containsKey(it) }.forEach { setStatus(it, "introuvable") }
        val seen = synchronized(seenDevices) { seenDevices.values.take(8) }
        info.text = "Fin de recherche.\n" +
            "Vérifie que la montre n'est pas connectée à ces capteurs en Bluetooth.\n" +
            if (seen.isEmpty()) "Aucun appareil vu." else "Appareils vus :\n" + seen.joinToString("\n")
    }

    /** Décide si un appareil vu au scan correspond à un des deux capteurs. */
    private fun roleFor(name: String, services: List<UUID>): Role? {
        val n = name.uppercase()
        return when {
            services.contains(HR_SERVICE) || n.startsWith("HRM") -> Role.HR
            services.contains(CSC_SERVICE) || "S3" in n || "MAGENE" in n || "CADENCE" in n -> Role.CAD
            else -> null
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val name = try {
                device.name ?: result.scanRecord?.deviceName
            } catch (_: SecurityException) {
                result.scanRecord?.deviceName
            } ?: "sans nom"
            val services = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid }
            val address = try { device.address } catch (_: SecurityException) { return }
            synchronized(seenDevices) { seenDevices[address] = "$name (${result.rssi} dBm)" }

            val role = roleFor(name, services) ?: return
            runOnUiThread {
                if (gatts.containsKey(role) || claimedAddresses.containsValue(address)) return@runOnUiThread
                connect(role, device, name)
                if (Role.values().all { gatts.containsKey(it) }) {
                    stopScan()
                    info.text = "Capteurs trouvés."
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            runOnUiThread {
                scanning = false
                info.text = "Échec de recherche Bluetooth (code $errorCode). Relance."
            }
        }
    }

    // ---------------------------------------------------------------- Connexion GATT

    @Suppress("MissingPermission")
    private fun connect(role: Role, device: BluetoothDevice, name: String) {
        setStatus(role, "connexion à $name…")
        claimedAddresses[role] = device.address
        val gatt = device.connectGatt(this, false, GattCallback(role, name), BluetoothDevice.TRANSPORT_LE)
        if (gatt != null) gatts[role] = gatt else claimedAddresses.remove(role)
    }

    private inner class GattCallback(val role: Role, val name: String) : BluetoothGattCallback() {

        @Suppress("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                runOnUiThread { setStatus(role, "$name connecté, lecture des services…") }
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                try { gatt.close() } catch (_: SecurityException) { }
                runOnUiThread { onSensorLost(role, gatt.device) }
            }
        }

        @Suppress("MissingPermission", "DEPRECATION")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val (serviceId, charId) = if (role == Role.HR) HR_SERVICE to HR_MEASUREMENT else CSC_SERVICE to CSC_MEASUREMENT
            val characteristic = gatt.getService(serviceId)?.getCharacteristic(charId)
            if (status != BluetoothGatt.GATT_SUCCESS || characteristic == null) {
                runOnUiThread { setStatus(role, "$name ne fournit pas la mesure attendue") }
                gatt.disconnect()
                return
            }
            gatt.setCharacteristicNotification(characteristic, true)
            val descriptor = characteristic.getDescriptor(CCC_DESCRIPTOR) ?: return
            val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (Build.VERSION.SDK_INT >= 33) {
                gatt.writeDescriptor(descriptor, enable)
            } else {
                descriptor.value = enable
                gatt.writeDescriptor(descriptor)
            }
            runOnUiThread { setStatus(role, "$name ✓") }
        }

        // Android 13 et plus
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            handleMeasurement(role, value)
        }

        // Android 12 et moins
        @Deprecated("Remplacé à partir d'Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            handleMeasurement(role, characteristic.value ?: return)
        }
    }

    private fun handleMeasurement(role: Role, data: ByteArray) {
        when (role) {
            Role.HR -> {
                val bpm = BleParsers.heartRate(data) ?: return
                runOnUiThread { renderBpm(bpm) }
            }
            Role.CAD -> {
                val crank = BleParsers.crank(data) ?: return
                runOnUiThread {
                    cadence.update(crank, SystemClock.elapsedRealtime())
                    renderRpm()
                }
            }
        }
    }

    /** Capteur perdu (hors de portée, éteint) : on retente automatiquement. */
    @Suppress("MissingPermission")
    private fun onSensorLost(role: Role, device: BluetoothDevice) {
        gatts.remove(role)
        claimedAddresses.remove(role)
        if (role == Role.HR) renderBpm(null) else { cadence.reset(); renderRpm() }
        if (!active) return
        setStatus(role, "déconnecté, nouvelle tentative…")
        handler.postDelayed({
            if (active && !gatts.containsKey(role)) {
                try {
                    val name = device.name ?: role.label
                    connect(role, device, name)
                } catch (_: SecurityException) { setStatus(role, "autorisation manquante") }
            }
        }, RECONNECT_DELAY_MS)
    }

    // ---------------------------------------------------------------- Fenêtre flottante

    private fun requestOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            Toast.makeText(this, "Autorise Velo à s'afficher par-dessus les autres applications.", Toast.LENGTH_LONG).show()
        } else info.text = "Superposition autorisée. La fenêtre flottante arrive à la prochaine étape."
    }

    // ---------------------------------------------------------------- Fin

    @Suppress("MissingPermission")
    override fun onDestroy() {
        active = false
        handler.removeCallbacksAndMessages(null)
        stopScan()
        gatts.values.forEach {
            try { it.disconnect(); it.close() } catch (_: SecurityException) { }
        }
        gatts.clear()
        super.onDestroy()
    }
}
