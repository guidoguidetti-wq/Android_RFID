package com.rfid.reader.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.rfid.reader.encoding.EncodingService
import com.rfid.reader.encoding.EpcEntry
import com.rfid.reader.encoding.EpcStatus
import com.rfid.reader.encoding.ItemLocation
import com.rfid.reader.encoding.ProductLookup
import com.rfid.reader.network.ProductResponse
import com.rfid.reader.network.RetrofitClient
import com.rfid.reader.rfid.RFIDManager
import com.rfid.reader.utils.BeepHelper
import com.rfid.reader.utils.SessionManager
import com.rfid.reader.utils.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Encoding Scan: associa a un prodotto gli EPC letti, registrandoli in Items.
 * Tutto lo stato è modificato solo dal main thread.
 */
class EncodingScanViewModel(application: Application) : AndroidViewModel(application) {

    enum class MessageType { INFO, SUCCESS, WARNING, ERROR }

    data class UiState(
        val connection: RFIDManager.ConnectionState = RFIDManager.ConnectionState.DISCONNECTED,
        val autoEncode: Boolean = true,
        val location: ItemLocation? = null,
        val product: ProductResponse? = null,
        val productMessage: String = "",
        val scanning: Boolean = false,
        val busy: Boolean = false,
        val entries: List<EpcEntry> = emptyList(),
        val message: String = "",
        val messageType: MessageType = MessageType.INFO
    ) {
        val canStart: Boolean
            get() = connection == RFIDManager.ConnectionState.CONNECTED && product != null &&
                location != null && !scanning && !busy
    }

    data class SavePlan(
        val product: ProductResponse,
        val location: ItemLocation,
        val newCount: Int,
        val otherProductCount: Int,
        val sameProductCount: Int,
        val errorCount: Int
    )

    private val rfidManager = RFIDManager.getInstance(application)
    private val settings = SettingsManager(application)
    private val session = SessionManager(application)
    private val beepHelper = BeepHelper.getInstance(application)
    private val service = EncodingService(RetrofitClient.apiService)

    private val _ui = MutableLiveData(UiState(autoEncode = settings.isAutoEncode()))
    val ui: LiveData<UiState> = _ui
    private val state: UiState get() = _ui.value!!

    private val entries = linkedMapOf<String, EpcEntry>()
    private val readerMutex = Mutex()
    private var lookupCode: String? = null
    private var lookupJob: Job? = null
    private var checkJob: Job? = null
    private var autoJob: Job? = null
    private var inForeground = false
    private var autoStartPending = false

    init {
        viewModelScope.launch {
            rfidManager.connectionState.collect { connection ->
                update { copy(connection = connection) }
                if (connection != RFIDManager.ConnectionState.CONNECTED) stop()
                startAutoIfPending()
            }
        }
        viewModelScope.launch {
            var wasPressed = false
            rfidManager.triggerPressed.collect { pressed ->
                if (wasPressed && !pressed && inForeground) onTriggerReleased()
                wasPressed = pressed
            }
        }
        viewModelScope.launch {
            rfidManager.tagReadFlow.collect { tags -> tags.forEach { onTagRead(it.tagID) } }
        }
    }

    private fun update(change: UiState.() -> UiState) {
        _ui.value = state.change()
    }

    private fun showMessage(type: MessageType, text: String) =
        update { copy(message = text, messageType = type) }

    private fun publishEntries() = update { copy(entries = this@EncodingScanViewModel.entries.values.reversed()) }

    // ---- Ciclo di vita / reader ----

    private fun power() = settings.getFunctionPower(SettingsManager.FUNCTION_ENCODING_SCAN)

    /** Luogo e zona predefiniti dell'utente (usr_def_place / usr_def_zone); null se uno dei due manca */
    private fun currentLocation(): ItemLocation? {
        val place = session.getUserPlace()
        val zone = session.getUserZone()
        return if (place.isNullOrBlank() || zone.isNullOrBlank()) null else ItemLocation(place, zone)
    }

    fun connectReader() {
        viewModelScope.launch { rfidManager.connectToReader(power = power()) }
    }

    fun onResume() {
        inForeground = true
        update { copy(location = currentLocation()) }
        val autoEncode = settings.isAutoEncode()
        if (autoEncode != state.autoEncode) {
            autoStartPending = false
            clear()
            update { copy(autoEncode = autoEncode) }
        }
        viewModelScope.launch(Dispatchers.IO) { rfidManager.setTransmitPower(power()) }
        startAutoIfPending()
    }

    fun onPause() {
        inForeground = false
        stop()
    }

    fun disconnectReader() = rfidManager.disconnect()

    override fun onCleared() {
        super.onCleared()
        rfidManager.dispose()
    }

    // ---- Prodotto ----

    /** Se il codice viene modificato, il prodotto validato in precedenza non è più utilizzabile. */
    fun onCodeEdited(text: String) {
        if (text.trim() == lookupCode) return
        lookupJob?.cancel()
        lookupCode = null
        autoStartPending = false
        update { copy(product = null, productMessage = "") }
    }

    fun loadProduct(rawCode: String) {
        val code = rawCode.trim()
        if (state.scanning || state.busy) return
        lookupJob?.cancel()
        lookupCode = code
        autoStartPending = false
        if (code.isEmpty()) {
            update { copy(product = null, productMessage = "Inserisci il codice prodotto") }
            return
        }
        update { copy(product = null, productMessage = "Ricerca prodotto...") }
        lookupJob = viewModelScope.launch {
            when (val result = service.findProduct(code)) {
                is ProductLookup.Found -> {
                    update { copy(product = result.product, productMessage = "") }
                    autoStartPending = state.autoEncode
                    startAutoIfPending()
                }
                ProductLookup.NotFound -> update { copy(productMessage = "Prodotto non trovato: $code") }
                is ProductLookup.Failed ->
                    update { copy(productMessage = "Impossibile verificare il prodotto: ${result.reason}") }
            }
        }
    }

    // ---- Lettura ----

    private fun onTriggerReleased() {
        when {
            state.scanning && !state.autoEncode -> stop()
            !state.scanning -> start()
        }
    }

    private fun startAutoIfPending() {
        if (autoStartPending && inForeground && state.autoEncode && state.canStart) start()
    }

    fun start() {
        if (!state.canStart) return
        autoStartPending = false
        if (state.autoEncode) startAutoEncode() else startManual()
    }

    private fun startManual() {
        update { copy(scanning = true, message = "") }
        viewModelScope.launch { setInventory(true) }
    }

    /** Ferma la lettura in corso; non interrompe mai una registrazione già iniziata. */
    fun stop() {
        if (!state.scanning) return
        autoJob?.cancel()
        update { copy(scanning = false) }
        viewModelScope.launch { setInventory(false) }
    }

    private suspend fun setInventory(on: Boolean) = readerMutex.withLock {
        withContext(Dispatchers.IO) {
            // Se nel frattempo la lettura è stata fermata, non riavviare il reader
            if (!on) rfidManager.stopInventory() else if (state.scanning) rfidManager.startInventory()
        }
    }

    private fun onTagRead(epc: String?) {
        if (epc.isNullOrBlank() || !state.scanning || entries.containsKey(epc)) return
        entries[epc] = EpcEntry(epc)
        publishEntries()
        beepHelper.playBeep()
        if (!state.autoEncode) scheduleCheck()
    }

    private fun scheduleCheck() {
        if (checkJob?.isActive == true) return
        checkJob = viewModelScope.launch {
            while (true) {
                delay(CHECK_DELAY_MS)
                val pending = entries.values.filter { it.status == EpcStatus.PENDING }.map { it.epc }
                if (pending.isEmpty()) break
                merge(service.check(pending))
            }
        }
    }

    private fun merge(results: List<EpcEntry>) {
        results.forEach { if (entries.containsKey(it.epc)) entries[it.epc] = it }
        publishEntries()
    }

    fun clear() {
        if (state.busy) return
        checkJob?.cancel()
        entries.clear()
        publishEntries()
        showMessage(MessageType.INFO, "")
    }

    // ---- Auto-Encode ----

    private fun startAutoEncode() {
        val product = state.product ?: return
        val location = state.location ?: return
        entries.clear()
        publishEntries()
        update { copy(scanning = true, message = "Lettura in corso...", messageType = MessageType.INFO) }
        autoJob = viewModelScope.launch {
            setInventory(true)
            delay(AUTO_READ_WINDOW_MS)
            // Da qui stop() non annulla più il job: verifica e registrazione vanno a termine
            update { copy(scanning = false, busy = true) }
            try {
                setInventory(false)
                completeAutoEncode(product, location)
            } finally {
                update { copy(busy = false) }
            }
        }
    }

    private suspend fun completeAutoEncode(product: ProductResponse, location: ItemLocation) {
        if (entries.isEmpty()) {
            showMessage(MessageType.WARNING, "Nessun tag letto. Avvicina il tag e premi START.")
            return
        }
        showMessage(MessageType.INFO, "Verifica in corso...")
        merge(service.check(entries.keys.toList()))
        if (entries.size > 1) {
            showMessage(
                MessageType.ERROR,
                "Letti ${entries.size} tag: nessuna registrazione. Lascia un solo tag in campo e premi START."
            )
            return
        }
        val entry = entries.values.first()
        when (entry.status) {
            EpcStatus.NEW -> {
                merge(service.save(listOf(entry.epc), product, location))
                if (entries[entry.epc]?.status == EpcStatus.SAVED) {
                    beepHelper.playDoubleBeep()
                    showMessage(MessageType.SUCCESS, "Tag registrato su ${product.product_id}")
                } else {
                    showMessage(MessageType.ERROR, "Registrazione non riuscita. Premi START per riprovare.")
                }
            }
            EpcStatus.EXISTING -> showMessage(MessageType.WARNING, "Tag già registrato: nessuna modifica.")
            else -> showMessage(MessageType.ERROR, "Verifica non riuscita: tag non registrato. Premi START per riprovare.")
        }
    }

    // ---- Conferma manuale ----

    /** Ferma la lettura e riverifica gli EPC, così la conferma si basa su dati aggiornati. */
    suspend fun prepareSave(): SavePlan? {
        val product = state.product ?: return null
        val location = state.location ?: return null
        if (state.busy) return null
        stop()
        checkJob?.cancel()
        update { copy(busy = true, message = "Verifica in corso...", messageType = MessageType.INFO) }
        try {
            merge(service.check(entries.values.filter { it.status != EpcStatus.SAVED }.map { it.epc }))
        } finally {
            update { copy(busy = false, message = "") }
        }
        val existing = entries.values.filter { it.status == EpcStatus.EXISTING || it.status == EpcStatus.SAVED }
        return SavePlan(
            product = product,
            location = location,
            newCount = entries.values.count { it.status == EpcStatus.NEW },
            otherProductCount = existing.count { it.productId != product.product_id },
            sameProductCount = existing.count { it.productId == product.product_id },
            errorCount = entries.values.count { it.status == EpcStatus.CHECK_ERROR }
        )
    }

    /** @param reassign se true associa al prodotto anche gli EPC già registrati su altri prodotti */
    fun save(plan: SavePlan, reassign: Boolean) {
        if (state.busy) return
        val newEpcs = entries.values.filter { it.status == EpcStatus.NEW }.map { it.epc }
        val reassigned = if (!reassign) emptyList() else entries.values.filter {
            it.productId != plan.product.product_id &&
                (it.status == EpcStatus.EXISTING || it.status == EpcStatus.SAVED)
        }.map { it.epc }
        val total = newEpcs.size + reassigned.size
        if (total == 0) return
        update { copy(busy = true, message = "Registrazione in corso...", messageType = MessageType.INFO) }
        viewModelScope.launch {
            try {
                // Per gli item già esistenti cambia solo il prodotto, non la posizione
                val results = service.save(newEpcs, plan.product, plan.location) +
                    service.save(reassigned, plan.product, null)
                merge(results)
                val saved = results.count { it.status == EpcStatus.SAVED }
                if (saved == total) {
                    beepHelper.playDoubleBeep()
                    showMessage(MessageType.SUCCESS, "Registrati $saved tag su ${plan.product.product_id}")
                } else {
                    showMessage(
                        MessageType.ERROR,
                        "Registrati $saved tag su $total. Premi CONFIRM per riprovare gli altri."
                    )
                }
            } finally {
                update { copy(busy = false) }
            }
        }
    }

    private companion object {
        const val AUTO_READ_WINDOW_MS = 2000L
        const val CHECK_DELAY_MS = 300L
    }
}
