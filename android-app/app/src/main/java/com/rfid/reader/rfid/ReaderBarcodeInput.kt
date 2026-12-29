package com.rfid.reader.rfid

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lettura di barcode con lo scanner del reader RFID per una schermata.
 * Quando [setEnabled] è true (e la schermata è in primo piano) il grilletto legge i barcode, altrimenti i tag RFID.
 */
class ReaderBarcodeInput(context: Context, private val scope: CoroutineScope) {
    private val rfidManager = RFIDManager.getInstance(context)
    private val scanner = BarcodeScannerManager.getInstance(context)
    private val triggerMutex = Mutex()

    private var foreground = false
    private var enabled = false

    /** Grilletto assegnato allo scanner barcode */
    var barcodeTrigger = false
        private set

    val available: StateFlow<Boolean> = scanner.available
    val barcodes: Flow<String> = scanner.barcodes.filter { foreground }

    init {
        scope.launch {
            rfidManager.connectionState.collect { state ->
                barcodeTrigger = false // alla connessione il reader riparte in modalità RFID
                if (state == RFIDManager.ConnectionState.CONNECTED) scanner.connect(rfidManager.readerName)
                updateTrigger()
            }
        }
        scope.launch { scanner.available.collect { updateTrigger() } }
    }

    fun setEnabled(value: Boolean) {
        enabled = value
        updateTrigger()
    }

    fun onResume() {
        foreground = true
        updateTrigger()
    }

    fun onPause() {
        foreground = false
        updateTrigger()
    }

    /** Avvia la lettura come premendo il grilletto. */
    fun scan() = scanner.pullTrigger()

    private fun updateTrigger() {
        val connected = rfidManager.connectionState.value == RFIDManager.ConnectionState.CONNECTED
        val barcode = foreground && enabled && scanner.available.value
        if (!connected || barcode == barcodeTrigger) return
        barcodeTrigger = barcode
        scope.launch {
            triggerMutex.withLock { withContext(Dispatchers.IO) { rfidManager.setBarcodeTrigger(barcodeTrigger) } }
        }
    }

    /** Da chiamare prima di disconnettere il reader. */
    fun disconnect() {
        scanner.disconnect()
        if (barcodeTrigger) rfidManager.setBarcodeTrigger(false)
        barcodeTrigger = false
    }
}
