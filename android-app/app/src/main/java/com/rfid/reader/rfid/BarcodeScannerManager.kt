package com.rfid.reader.rfid

import android.content.Context
import android.util.Log
import com.zebra.scannercontrol.DCSSDKDefs
import com.zebra.scannercontrol.DCSScannerInfo
import com.zebra.scannercontrol.FirmwareUpdateEvent
import com.zebra.scannercontrol.IDcsSdkApiDelegate
import com.zebra.scannercontrol.SDKHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Codice letto dallo scanner; [type] è il tipo di simbologia dell'SDK Zebra. */
data class ScannedCode(val text: String, val type: Int) {
    val isDatamatrix: Boolean get() = type == TYPE_DATA_MATRIX || type == TYPE_GS1_DATAMATRIX

    companion object {
        // Valori di com.zebra.barcode.sdk.BarcodeDataEventArgs.BarcodeType
        const val TYPE_EAN_13 = 11
        const val TYPE_DATA_MATRIX = 27
        const val TYPE_GS1_DATAMATRIX = 193
    }
}

/** Lettore barcode integrato nel reader RFID Zebra. Se il reader non lo ha, [available] resta false. */
class BarcodeScannerManager private constructor(private val context: Context) : IDcsSdkApiDelegate {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var sdk: SDKHandler? = null
    @Volatile private var scannerId: Int? = null

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available

    private val _scans = MutableSharedFlow<ScannedCode>(extraBufferCapacity = 5)
    val scans: SharedFlow<ScannedCode> = _scans
    val barcodes: Flow<String> = _scans.map { it.text }

    /** @param readerName nome Bluetooth del reader RFID connesso */
    fun connect(readerName: String?) {
        scope.launch {
            mutex.withLock {
                if (_available.value) return@withLock
                try {
                    val handler = sdk ?: createSdk().also { sdk = it }
                    for (attempt in 1..CONNECT_ATTEMPTS) {
                        val scanner = findScanner(handler, readerName)
                        if (scanner != null) {
                            val result = if (scanner.isActive) DCSSDKDefs.DCSSDK_RESULT.DCSSDK_RESULT_SUCCESS
                            else handler.dcssdkEstablishCommunicationSession(scanner.scannerID)
                            Log.d(TAG, "Barcode scanner ${scanner.scannerName}: $result")
                            if (result == DCSSDKDefs.DCSSDK_RESULT.DCSSDK_RESULT_SUCCESS) {
                                scannerId = scanner.scannerID
                                _available.value = true
                                return@withLock
                            }
                        }
                        delay(1000)
                    }
                    Log.d(TAG, "No barcode scanner on reader $readerName")
                } catch (e: Exception) {
                    Log.w(TAG, "Barcode scanner not available", e)
                }
            }
        }
    }

    private suspend fun createSdk(): SDKHandler = withContext(Dispatchers.Main) {
        SDKHandler(context).apply {
            dcssdkSetDelegate(this@BarcodeScannerManager)
            dcssdkSetOperationalMode(DCSSDKDefs.DCSSDK_MODE.DCSSDK_OPMODE_BT_NORMAL)
            dcssdkSubsribeForEvents(
                DCSSDKDefs.DCSSDK_EVENT.DCSSDK_EVENT_BARCODE.value or
                    DCSSDKDefs.DCSSDK_EVENT.DCSSDK_EVENT_SCANNER_APPEARANCE.value or
                    DCSSDKDefs.DCSSDK_EVENT.DCSSDK_EVENT_SCANNER_DISAPPEARANCE.value or
                    DCSSDKDefs.DCSSDK_EVENT.DCSSDK_EVENT_SESSION_ESTABLISHMENT.value or
                    DCSSDKDefs.DCSSDK_EVENT.DCSSDK_EVENT_SESSION_TERMINATION.value
            )
            dcssdkEnableAvailableScannersDetection(true)
        }
    }

    private fun findScanner(handler: SDKHandler, readerName: String?): DCSScannerInfo? {
        val scanners = (handler.dcssdkGetAvailableScannersList().orEmpty() +
            handler.dcssdkGetActiveScannersList().orEmpty()).distinctBy { it.scannerID }
        Log.d(TAG, "Scanners: ${scanners.map { it.scannerName }}, reader: $readerName")
        return scanners.firstOrNull { it.scannerName == readerName }
            ?: scanners.filter { it.scannerName.orEmpty().contains("RFD", ignoreCase = true) }.singleOrNull()
    }

    fun disconnect() {
        scope.launch {
            mutex.withLock {
                val id = scannerId ?: return@withLock
                try {
                    sdk?.dcssdkTerminateCommunicationSession(id)
                } catch (e: Exception) {
                    Log.w(TAG, "Error closing barcode scanner", e)
                }
                scannerId = null
                _available.value = false
            }
        }
    }

    /** Attiva la lettura del barcode, come premendo il grilletto. */
    fun pullTrigger() {
        val id = scannerId ?: return
        scope.launch {
            try {
                val result = sdk?.dcssdkExecuteCommandOpCodeInXMLForScanner(
                    DCSSDKDefs.DCSSDK_COMMAND_OPCODE.DCSSDK_DEVICE_PULL_TRIGGER,
                    "<inArgs><scannerID>$id</scannerID></inArgs>", StringBuilder(), id
                )
                Log.d(TAG, "Pull trigger: $result")
            } catch (e: Exception) {
                Log.w(TAG, "Pull trigger failed", e)
            }
        }
    }

    override fun dcssdkEventBarcode(data: ByteArray?, type: Int, fromScannerId: Int) {
        val code = data?.let { String(it) }?.trim().orEmpty()
        if (code.isNotEmpty()) _scans.tryEmit(ScannedCode(code, type))
    }

    override fun dcssdkEventCommunicationSessionTerminated(id: Int) {
        if (id == scannerId) {
            scannerId = null
            _available.value = false
        }
    }

    override fun dcssdkEventCommunicationSessionEstablished(scanner: DCSScannerInfo?) {}
    override fun dcssdkEventScannerAppeared(scanner: DCSScannerInfo?) {}
    override fun dcssdkEventScannerDisappeared(id: Int) {}
    override fun dcssdkEventImage(data: ByteArray?, id: Int) {}
    override fun dcssdkEventVideo(data: ByteArray?, id: Int) {}
    override fun dcssdkEventBinaryData(data: ByteArray?, id: Int) {}
    override fun dcssdkEventFirmwareUpdate(event: FirmwareUpdateEvent?) {}
    override fun dcssdkEventAuxScannerAppeared(scanner: DCSScannerInfo?, aux: DCSScannerInfo?) {}

    companion object {
        private const val TAG = "BarcodeScannerManager"
        private const val CONNECT_ATTEMPTS = 3

        @Volatile private var INSTANCE: BarcodeScannerManager? = null

        fun getInstance(context: Context): BarcodeScannerManager = INSTANCE ?: synchronized(this) {
            INSTANCE ?: BarcodeScannerManager(context.applicationContext).also { INSTANCE = it }
        }
    }
}
