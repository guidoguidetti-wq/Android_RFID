package com.rfid.reader

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.zxing.integration.android.IntentIntegrator
import com.rfid.reader.databinding.ActivityEncodingScanBinding
import com.rfid.reader.databinding.ItemEncodingEpcBinding
import com.rfid.reader.encoding.EpcEntry
import com.rfid.reader.encoding.EpcStatus
import com.rfid.reader.rfid.RFIDManager.ConnectionState
import com.rfid.reader.utils.SettingsManager
import com.rfid.reader.viewmodel.EncodingScanViewModel
import com.rfid.reader.viewmodel.EncodingScanViewModel.MessageType
import kotlinx.coroutines.launch

/** Schermata comune a Encoding Scan ed Encoding Write (vedi [intent]). */
class EncodingScanActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEncodingScanBinding
    private lateinit var viewModel: EncodingScanViewModel
    private val adapter = EpcAdapter()
    private val writeMode by lazy { intent.getBooleanExtra(EncodingScanViewModel.EXTRA_WRITE_MODE, false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEncodingScanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        viewModel = ViewModelProvider(this)[EncodingScanViewModel::class.java]

        title = if (writeMode) "Encoding Write" else "Encoding Scan"
        binding.tvTitle.text = title
        binding.rvEpcs.layoutManager = LinearLayoutManager(this)
        binding.rvEpcs.adapter = adapter
        setupListeners()
        viewModel.ui.observe(this) { render(it) }
        lifecycleScope.launch { viewModel.barcodes.collect { onProductCode(it) } }

        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) viewModel.connectReader()
        else ActivityCompat.requestPermissions(this, missing.toTypedArray(), PERMISSION_REQUEST_CODE)
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { close() }
        binding.btnSettings.setOnClickListener {
            startActivity(FunctionSettingsActivity.intent(this, if (writeMode) SettingsManager.FUNCTION_ENCODING_WRITE else SettingsManager.FUNCTION_ENCODING_SCAN))
        }
        binding.etProductCode.doAfterTextChanged { viewModel.onCodeEdited(it?.toString().orEmpty()) }
        binding.etProductCode.setOnEditorActionListener { _, _, event ->
            if (event == null || event.action == KeyEvent.ACTION_DOWN) searchProduct()
            true
        }
        binding.btnSearchProduct.setOnClickListener { searchProduct() }
        binding.btnScanBarcode.setOnClickListener {
            IntentIntegrator(this)
                .setCaptureActivity(PortraitCaptureActivity::class.java)
                .setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES)
                .setPrompt("Scansiona il codice prodotto")
                .setBeepEnabled(true)
                .setBarcodeImageEnabled(false)
                .initiateScan()
        }
        binding.btnReaderBarcode.setOnClickListener { viewModel.scanBarcode() }
        binding.btnStart.setOnClickListener { viewModel.start() }
        binding.btnStop.setOnClickListener { viewModel.stop() }
        binding.btnClear.setOnClickListener { viewModel.clear() }
        binding.btnConfirm.setOnClickListener { confirmSave() }
    }

    private fun onProductCode(code: String) {
        binding.etProductCode.setText(code.trim())
        searchProduct()
    }

    /** Durante una registrazione non si esce: il tag potrebbe restare scritto ma non registrato. */
    private fun close() {
        if (viewModel.ui.value?.busy == true)
            Toast.makeText(this, "Operazione in corso, attendi", Toast.LENGTH_SHORT).show()
        else finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = close()

    private fun searchProduct() {
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(binding.etProductCode.windowToken, 0)
        viewModel.loadProduct(binding.etProductCode.text.toString())
    }

    private fun render(ui: EncodingScanViewModel.UiState) {
        val idle = !ui.scanning && !ui.busy
        binding.etProductCode.isEnabled = idle
        binding.btnSearchProduct.isEnabled = idle
        binding.btnScanBarcode.isEnabled = idle
        binding.btnReaderBarcode.isEnabled = idle
        binding.btnReaderBarcode.visibility = if (ui.scannerAvailable) View.VISIBLE else View.GONE
        binding.btnSettings.isEnabled = !ui.busy

        binding.tvEncoding.visibility = if (ui.writeMode) View.VISIBLE else View.GONE
        binding.tvEncoding.text = ui.encodingError ?: "SGTIN-96 • Azienda: ${ui.companyPrefix}"
        binding.tvEncoding.setTextColor(Color.parseColor(if (ui.encodingError == null) GREY else RED))

        val product = ui.product
        binding.tvProduct.text = if (product != null)
            "${product.product_id} — ${product.fldd01 ?: "(senza descrizione)"}"
        else ui.productMessage
        binding.tvProduct.setTextColor(Color.parseColor(if (product != null) GREEN else GREY))

        binding.tvMode.text = if (ui.autoEncode) "Auto-Encode: ON (un solo tag in campo)" else "Auto-Encode: OFF"
        val location = ui.location
        binding.tvLocation.text = if (location != null) "Luogo: ${location.placeId} • Zona: ${location.zoneId}"
        else "Luogo o zona predefiniti dell'utente mancanti: esci e rifai il login"
        binding.tvLocation.setTextColor(Color.parseColor(if (location != null) GREY else RED))
        binding.tvCount.text = ui.entries.size.toString()
        val existing = ui.entries.count { it.status == EpcStatus.EXISTING }
        binding.tvExisting.text = if (existing > 0) "$existing già registrati" else ""

        binding.tvMessage.text = ui.message
        binding.tvMessage.setTextColor(Color.parseColor(when (ui.messageType) {
            MessageType.INFO -> GREY
            MessageType.SUCCESS -> GREEN
            MessageType.WARNING -> ORANGE
            MessageType.ERROR -> RED
        }))
        adapter.submit(ui.entries)

        val manual = if (ui.autoEncode) View.GONE else View.VISIBLE
        binding.btnStop.visibility = manual
        binding.btnClear.visibility = manual
        binding.btnConfirm.visibility = manual
        binding.btnStart.isEnabled = ui.canStart
        binding.btnStop.isEnabled = ui.scanning
        binding.btnClear.isEnabled = !ui.busy && ui.entries.isNotEmpty()
        binding.btnConfirm.isEnabled = !ui.busy && product != null && location != null &&
            ui.encodingError == null && ui.entries.isNotEmpty()

        binding.tvReaderStatus.text = when (ui.connection) {
            ConnectionState.CONNECTED -> "Reader Connected"
            ConnectionState.CONNECTING -> "Connecting..."
            ConnectionState.DISCONNECTED -> "Reader Disconnected"
            ConnectionState.ERROR -> "Connection Error"
        }
        binding.tvReaderStatus.setTextColor(
            Color.parseColor(if (ui.connection == ConnectionState.CONNECTED) GREEN else RED)
        )
    }

    private fun confirmSave() {
        lifecycleScope.launch {
            val plan = viewModel.prepareSave() ?: return@launch
            val text = buildString {
                append("Prodotto: ${plan.product.product_id} — ${plan.product.fldd01.orEmpty()}\n")
                append("Luogo: ${plan.location.placeId} • Zona: ${plan.location.zoneId}\n\n")
                append(if (writeMode) "Tag da scrivere e registrare: ${plan.newCount}" else "Nuovi da registrare: ${plan.newCount}")
                if (writeMode && plan.newCount > 0) append("\nL'EPC attuale sul tag verrà sostituito.")
                if (plan.sameProductCount > 0) append("\nGià su questo prodotto: ${plan.sameProductCount}")
                if (plan.otherProductCount > 0) append("\nGià registrati su altro prodotto: ${plan.otherProductCount}")
                if (plan.errorCount > 0) append("\nNon verificati (esclusi): ${plan.errorCount}")
            }
            val dialog = AlertDialog.Builder(this@EncodingScanActivity)
                .setTitle("Conferma registrazione")
                .setMessage(text)
                .setNegativeButton("Annulla", null)
            if (plan.newCount > 0) {
                dialog.setPositiveButton(when {
                    writeMode -> "Scrivi"
                    plan.otherProductCount > 0 -> "Solo nuovi"
                    else -> "Registra"
                }) { _, _ ->
                    viewModel.save(plan, reassign = false)
                }
            }
            if (plan.otherProductCount > 0 && !writeMode) {
                dialog.setNeutralButton("Riassocia anche esistenti") { _, _ -> viewModel.save(plan, reassign = true) }
            }
            dialog.show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result == null) {
            super.onActivityResult(requestCode, resultCode, data)
        } else if (result.contents != null) {
            onProductCode(result.contents)
        }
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
            Toast.makeText(this, "Permessi Bluetooth necessari per usare il reader RFID", Toast.LENGTH_LONG).show()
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

    private class EpcAdapter : RecyclerView.Adapter<EpcAdapter.Holder>() {
        private var items: List<EpcEntry> = emptyList()

        class Holder(val binding: ItemEncodingEpcBinding) : RecyclerView.ViewHolder(binding.root)

        fun submit(list: List<EpcEntry>) {
            if (list == items) return
            items = list
            notifyDataSetChanged()
        }

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemEncodingEpcBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val productText = item.productId?.let { "$it — ${item.productDescription ?: "(senza descrizione)"}" }
            val (text, color) = when (item.status) {
                EpcStatus.PENDING -> "Da verificare" to GREY
                EpcStatus.NEW -> "Nuovo" to BLUE
                EpcStatus.EXISTING -> "Già registrato: ${productText ?: "nessun prodotto associato"}" to ORANGE
                EpcStatus.CHECK_ERROR -> "Verifica non riuscita" to RED
                EpcStatus.SAVED -> "Registrato: $productText" to GREEN
                EpcStatus.SAVE_ERROR -> (item.detail ?: "Registrazione non riuscita") to RED
                EpcStatus.WRITE_ERROR -> (item.detail ?: "Scrittura non riuscita") to RED
            }
            holder.binding.tvEpc.text = item.epc
            holder.binding.tvStatus.text = text
            holder.binding.tvStatus.setTextColor(Color.parseColor(color))
        }
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 100
        private const val GREEN = "#388E3C"
        private const val ORANGE = "#E65100"
        private const val RED = "#D32F2F"
        private const val BLUE = "#1976D2"
        private const val GREY = "#666666"

        fun intent(context: Context, writeMode: Boolean): Intent =
            Intent(context, EncodingScanActivity::class.java)
                .putExtra(EncodingScanViewModel.EXTRA_WRITE_MODE, writeMode)
    }
}
