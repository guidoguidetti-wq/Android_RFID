package com.rfid.reader

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.rfid.reader.databinding.ActivityEncodingBarcodeBinding
import com.rfid.reader.rfid.RFIDManager.ConnectionState
import com.rfid.reader.viewmodel.EncodingBarcodeViewModel
import com.rfid.reader.viewmodel.EncodingScanViewModel.MessageType

/** Encoding BarCode/BarCode: associa un datamatrix a un prodotto con due letture ottiche. */
class EncodingBarcodeActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEncodingBarcodeBinding
    private lateinit var viewModel: EncodingBarcodeViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEncodingBarcodeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        viewModel = ViewModelProvider(this)[EncodingBarcodeViewModel::class.java]
        title = "Encoding BarCode/BarCode"

        binding.btnBack.setOnClickListener { finish() }
        binding.btnClear.setOnClickListener { viewModel.clear() }
        viewModel.ui.observe(this) { render(it) }

        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) viewModel.connectReader()
        else ActivityCompat.requestPermissions(this, missing.toTypedArray(), PERMISSION_REQUEST_CODE)
    }

    private fun render(ui: EncodingBarcodeViewModel.UiState) {
        val product = ui.product
        binding.tvStep.text = if (product == null) "Leggi il BARCODE del prodotto" else "Leggi il DATAMATRIX"
        binding.tvBarcode.text = ui.barcode.ifEmpty { "—" }
        binding.tvProduct.text = product?.let { it.fldd01 ?: "(senza descrizione)" }.orEmpty()
        binding.tvDatamatrix.text = ui.datamatrix.ifEmpty { "—" }
        binding.tvCount.text = if (product != null) "Registrati su questo prodotto: ${ui.savedCount}" else ""

        val location = ui.location
        binding.tvLocation.text = if (location != null) "Luogo: ${location.placeId} • Zona: ${location.zoneId}"
        else "Luogo o zona predefiniti dell'utente mancanti: esci e rifai il login"
        binding.tvLocation.setTextColor(Color.parseColor(if (location != null) GREY else RED))

        binding.tvMessage.text = ui.message
        binding.tvMessage.setTextColor(Color.parseColor(when (ui.messageType) {
            MessageType.INFO -> GREY
            MessageType.SUCCESS -> GREEN
            MessageType.WARNING -> ORANGE
            MessageType.ERROR -> RED
        }))
        binding.btnClear.isEnabled = !ui.busy && (product != null || ui.barcode.isNotEmpty())

        val ready = ui.connection == ConnectionState.CONNECTED && ui.scannerAvailable
        binding.tvReaderStatus.text = when (ui.connection) {
            ConnectionState.CONNECTED -> if (ready) "Reader Connected" else "Reader Connected • scanner non pronto"
            ConnectionState.CONNECTING -> "Connecting..."
            ConnectionState.DISCONNECTED -> "Reader Disconnected"
            ConnectionState.ERROR -> "Connection Error"
        }
        binding.tvReaderStatus.setTextColor(Color.parseColor(if (ready) GREEN else RED))
    }

    private fun requiredPermissions(): List<String> {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        return permissions
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != PERMISSION_REQUEST_CODE) return
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            viewModel.connectReader()
        } else {
            Toast.makeText(this, "Permessi Bluetooth necessari per usare il lettore", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    override fun onPause() {
        viewModel.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.disconnectReader()
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 100
        private const val GREEN = "#388E3C"
        private const val ORANGE = "#E65100"
        private const val RED = "#D32F2F"
        private const val GREY = "#666666"
    }
}
