package com.rfid.reader.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.rfid.reader.encoding.DatamatrixEncoder
import com.rfid.reader.encoding.EncodingService
import com.rfid.reader.encoding.ItemLocation
import com.rfid.reader.encoding.ProductLookup
import com.rfid.reader.network.ProductResponse
import com.rfid.reader.network.RetrofitClient
import com.rfid.reader.rfid.BarcodeScannerManager
import com.rfid.reader.rfid.RFIDManager
import com.rfid.reader.rfid.ScannedCode
import com.rfid.reader.utils.BeepHelper
import com.rfid.reader.utils.SessionManager
import com.rfid.reader.viewmodel.EncodingScanViewModel.MessageType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Encoding BarCode/BarCode: barcode del prodotto, poi uno o più datamatrix.
 * Ogni datamatrix viene registrato subito come item del prodotto; CLEAR torna al barcode.
 */
class EncodingBarcodeViewModel(application: Application) : AndroidViewModel(application) {

    data class UiState(
        val connection: RFIDManager.ConnectionState = RFIDManager.ConnectionState.DISCONNECTED,
        val scannerAvailable: Boolean = false,
        val location: ItemLocation? = null,
        val product: ProductResponse? = null,
        /** Ultimo barcode o datamatrix letto, mostrato anche se rifiutato */
        val barcode: String = "",
        val datamatrix: String = "",
        val savedCount: Int = 0,
        val busy: Boolean = false,
        val message: String = "",
        val messageType: MessageType = MessageType.INFO
    )

    private val rfidManager = RFIDManager.getInstance(application)
    private val scanner = BarcodeScannerManager.getInstance(application)
    private val session = SessionManager(application)
    private val beepHelper = BeepHelper.getInstance(application)
    private val service = EncodingService(RetrofitClient.apiService)
    private val encoder = DatamatrixEncoder(service)

    private val _ui = MutableLiveData(UiState())
    val ui: LiveData<UiState> = _ui
    private val state: UiState get() = _ui.value!!
    private var inForeground = false

    init {
        viewModelScope.launch {
            rfidManager.connectionState.collect { connection ->
                update { copy(connection = connection) }
                if (connection == RFIDManager.ConnectionState.CONNECTED) scanner.connect(rfidManager.readerName)
                enableBarcodeTrigger()
            }
        }
        viewModelScope.launch {
            scanner.available.collect { available ->
                update { copy(scannerAvailable = available) }
                enableBarcodeTrigger()
            }
        }
        // Una lettura alla volta: quelle fatte durante una registrazione restano in coda
        viewModelScope.launch {
            scanner.scans.collect { code -> if (inForeground) onScan(code) }
        }
    }

    private fun update(change: UiState.() -> UiState) {
        _ui.value = state.change()
    }

    private fun showMessage(type: MessageType, text: String) = update { copy(message = text, messageType = type) }

    fun connectReader() {
        viewModelScope.launch { rfidManager.connectToReader() }
    }

    /** In questa schermata il grilletto legge sempre i codici ottici. */
    private fun enableBarcodeTrigger() {
        if (!inForeground || !state.scannerAvailable || state.connection != RFIDManager.ConnectionState.CONNECTED) return
        viewModelScope.launch(Dispatchers.IO) { rfidManager.setBarcodeTrigger(true) }
    }

    fun onResume() {
        inForeground = true
        val place = session.getUserPlace()
        val zone = session.getUserZone()
        update {
            copy(location = if (place.isNullOrBlank() || zone.isNullOrBlank()) null else ItemLocation(place, zone))
        }
        enableBarcodeTrigger()
    }

    fun onPause() {
        inForeground = false
    }

    fun disconnectReader() {
        scanner.disconnect()
        rfidManager.setBarcodeTrigger(false)
        rfidManager.disconnect()
    }

    /** Azzera la lettura e torna al barcode del prodotto; gli item già registrati restano nel database. */
    fun clear() {
        if (state.busy) return
        update { copy(product = null, barcode = "", datamatrix = "", savedCount = 0, message = "") }
    }

    private suspend fun onScan(code: ScannedCode) {
        val product = state.product
        val location = state.location
        if (location == null) {
            showMessage(MessageType.ERROR, "Nessuna registrazione possibile: luogo o zona predefiniti mancanti.")
            return
        }
        update { copy(busy = true) }
        try {
            if (product == null) findProduct(code) else register(code, product, location)
        } finally {
            update { copy(busy = false) }
        }
    }

    private suspend fun findProduct(code: ScannedCode) {
        update { copy(barcode = code.text, datamatrix = "") }
        if (code.isDatamatrix) {
            showMessage(MessageType.WARNING, "Hai letto un datamatrix: leggi prima il barcode del prodotto.")
            return
        }
        showMessage(MessageType.INFO, "Ricerca prodotto...")
        when (val result = service.findProduct(code.text)) {
            is ProductLookup.Found -> {
                update { copy(product = result.product, savedCount = 0, message = "") }
                beepHelper.playBeep()
            }
            ProductLookup.NotFound -> showMessage(MessageType.ERROR, "Prodotto non trovato: ${code.text}")
            is ProductLookup.Failed ->
                showMessage(MessageType.ERROR, "Impossibile verificare il prodotto: ${result.reason}")
        }
    }

    private suspend fun register(code: ScannedCode, product: ProductResponse, location: ItemLocation) {
        update { copy(datamatrix = DatamatrixEncoder.itemId(code.text)) }
        showMessage(MessageType.INFO, "Registrazione in corso...")
        // Se si esce dalla schermata la registrazione iniziata va comunque a termine
        val result = withContext(kotlinx.coroutines.NonCancellable) { encoder.register(code, product, location) }
        when (result) {
            is DatamatrixEncoder.Result.Saved -> {
                beepHelper.playDoubleBeep()
                update { copy(savedCount = savedCount + 1) }
                showMessage(MessageType.SUCCESS, "Item registrato su ${product.product_id}")
            }
            is DatamatrixEncoder.Result.AlreadyRegistered -> showMessage(
                MessageType.WARNING,
                "Datamatrix già registrato (${result.productId ?: "nessun prodotto"}): nessuna modifica."
            )
            is DatamatrixEncoder.Result.Rejected -> showMessage(MessageType.ERROR, result.reason)
            is DatamatrixEncoder.Result.Failed -> showMessage(MessageType.ERROR, result.reason)
        }
    }

    override fun onCleared() {
        super.onCleared()
        rfidManager.dispose()
    }
}
