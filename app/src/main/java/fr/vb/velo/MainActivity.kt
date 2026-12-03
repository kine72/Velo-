package fr.vb.velo

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.UUID

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var scanButton: Button
    private val heartRateService = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
    private val cscService = UUID.fromString("00001816-0000-1000-8000-00805f9b34fb")
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasBlePermissions()) startScan() else status.text = "Autorisation Bluetooth nécessaire"
    }
    private val adapter: BluetoothAdapter? by lazy {
        (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    }
    private val scanner get() = adapter?.bluetoothLeScanner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
        }
        status = TextView(this).apply {
            text = "Velo\n\nPrêt à rechercher la Garmin Venu 2S et le Magene S3+."
            textSize = 18f
            gravity = Gravity.CENTER
        }
        scanButton = Button(this).apply {
            text = "Rechercher les capteurs"
            setOnClickListener { requestBlePermissions() }
        }
        val overlayButton = Button(this).apply {
            text = "Activer la fenêtre flottante"
            setOnClickListener { requestOverlay() }
        }
        root.addView(status)
        root.addView(scanButton)
        root.addView(overlayButton)
        setContentView(root)
    }

    private fun requestBlePermissions() {
        if (hasBlePermissions()) startScan() else {
            val requested = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            permissions.launch(requested)
        }
    }

    private fun hasBlePermissions(): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Suppress("MissingPermission")
    private fun startScan() {
        if (adapter?.isEnabled != true) {
            status.text = "Active le Bluetooth du téléphone puis relance la recherche."
            return
        }
        status.text = "Recherche BLE en cours…\nFais tourner les pédales pour réveiller le Magene S3+."
        val filters = listOf(
            android.bluetooth.le.ScanFilter.Builder().setServiceUuid(android.os.ParcelUuid(heartRateService)).build(),
            android.bluetooth.le.ScanFilter.Builder().setServiceUuid(android.os.ParcelUuid(cscService)).build()
        )
        scanner?.startScan(filters, android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
    }

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = try { result.device.name ?: "Capteur sans nom" } catch (_: SecurityException) { "Capteur BLE" }
            val services = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid }
            val kind = when {
                services.contains(heartRateService) -> "Cardio (service Bluetooth standard)"
                services.contains(cscService) -> "Cadence/vitesse (service Bluetooth standard)"
                else -> "Capteur BLE"
            }
            runOnUiThread {
                val line = "$kind : $name"
                if (!status.text.contains(line)) status.append("\n\n$line")
            }
        }
        override fun onScanFailed(errorCode: Int) { runOnUiThread { status.text = "Échec de recherche BLE : $errorCode" } }
    }

    private fun requestOverlay() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            Toast.makeText(this, "Autorise Velo à s'afficher par-dessus les autres applications.", Toast.LENGTH_LONG).show()
        } else status.text = "Autorisation de superposition accordée.\nLa fenêtre flottante sera activée dans la prochaine étape."
    }

    override fun onDestroy() {
        super.onDestroy()
        try { scanner?.stopScan(callback) } catch (_: SecurityException) { }
    }
}
