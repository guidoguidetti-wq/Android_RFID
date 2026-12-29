package com.rfid.reader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.zxing.integration.android.IntentIntegrator
import com.rfid.reader.databinding.ActivityShippingBinding
import com.rfid.reader.network.RetrofitClient
import com.rfid.reader.network.ShippingChecklistResponse
import com.rfid.reader.rfid.RFIDManager
import com.rfid.reader.rfid.RFIDManager.ConnectionState
import com.rfid.reader.rfid.ReaderBarcodeInput
import com.rfid.reader.utils.BeepHelper
import com.rfid.reader.utils.SessionManager
import com.rfid.reader.utils.SettingsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Shipping, pagina iniziale: checklist (o nessuna) e destinazione. Le letture avvengono in LettureSessionActivity. */
class ShippingActivity : AppCompatActivity() {
    private lateinit var binding: ActivityShippingBinding
    private lateinit var barcodeInput: ReaderBarcodeInput
    private val rfidManager by lazy { RFIDManager.getInstance(this) }
    private val settings by lazy { SettingsManager(this) }
    private val session by lazy { SessionManager(this) }
    private val api = RetrofitClient.apiService

    /** Id nell'ordine degli spinner, dopo la voce "Seleziona..." */
    private var placeIds: List<String> = emptyList()
    private var zoneIds: List<String> = emptyList()
    private var starting = false

    private val scanSession = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) binding.etChecklistCode.text.clear() // spedizione confermata
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityShippingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        barcodeInput = ReaderBarcodeInput(applicationContext, lifecycleScope)
        barcodeInput.setEnabled(true)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnSettings.setOnClickListener {
            startActivity(FunctionSettingsActivity.intent(this, SettingsManager.FUNCTION_SHIPPING))
        }
        binding.btnReaderBarcode.setOnClickListener { barcodeInput.scan() }
        binding.btnScanBarcode.setOnClickListener {
            IntentIntegrator(this)
                .setCaptureActivity(PortraitCaptureActivity::class.java)
                .setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES)
                .setPrompt("Scansiona il codice checklist")
                .setBeepEnabled(true)
                .setBarcodeImageEnabled(false)
                .initiateScan()
        }
        binding.btnNoChecklist.addOnCheckedChangeListener { _, _ -> updateChecklistMode() }
        binding.btnStart.setOnClickListener { start() }
        updateChecklistMode()

        lifecycleScope.launch { rfidManager.connectionState.collect { showConnection(it) } }
        lifecycleScope.launch { barcodeInput.available.collect { updateChecklistMode() } }
        lifecycleScope.launch {
            barcodeInput.barcodes.collect { code ->
                if (binding.btnNoChecklist.isChecked || starting) return@collect
                binding.etChecklistCode.setText(code)
                binding.etChecklistCode.setSelection(binding.etChecklistCode.length())
                BeepHelper.getInstance(applicationContext).playBeep()
            }
        }
        loadDestinations()

        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) connectReader()
        else ActivityCompat.requestPermissions(this, missing.toTypedArray(), PERMISSION_REQUEST_CODE)
    }

    private fun power() = settings.getFunctionPower(SettingsManager.FUNCTION_SHIPPING)

    private fun connectReader() {
        lifecycleScope.launch { rfidManager.connectToReader(power = power()) }
    }

    private fun showConnection(state: ConnectionState) {
        binding.tvReaderStatus.text = when (state) {
            ConnectionState.CONNECTED -> "Reader Connected"
            ConnectionState.CONNECTING -> "Connecting..."
            ConnectionState.DISCONNECTED -> "Reader Disconnected"
            ConnectionState.ERROR -> "Connection Error"
        }
        binding.tvReaderStatus.setTextColor(
            Color.parseColor(if (state == ConnectionState.CONNECTED) "#388E3C" else "#D32F2F")
        )
    }

    private fun updateChecklistMode() {
        val noChecklist = binding.btnNoChecklist.isChecked
        binding.etChecklistCode.isEnabled = !noChecklist
        binding.btnScanBarcode.isEnabled = !noChecklist
        binding.btnReaderBarcode.isVisible = barcodeInput.available.value && !noChecklist
        binding.tvNoChecklist.isVisible = noChecklist
        barcodeInput.setEnabled(!noChecklist)
    }

    // ---- Destinazione ----

    private fun loadDestinations() {
        lifecycleScope.launch {
            try {
                val places = api.getAllPlaces()
                val zones = api.getAllZones()
                if (!places.isSuccessful || !zones.isSuccessful) {
                    toast("Luoghi e zone non disponibili: errore server")
                    return@launch
                }
                val placeList = places.body().orEmpty()
                val zoneList = zones.body().orEmpty()
                placeIds = placeList.map { it.place_id }
                zoneIds = zoneList.map { it.zone_id }
                fill(binding.spinnerPlace, placeList.map { "${it.place_id} – ${it.place_name ?: it.place_id}" },
                    placeIds.indexOf(session.getUserPlace()))
                fill(binding.spinnerZone, zoneList.map { "${it.zone_id} – ${it.zone_name ?: it.zone_id}" },
                    zoneIds.indexOf(session.getUserZone()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Luoghi e zone non disponibili: ${e.message}")
            }
        }
    }

    private fun fill(spinner: Spinner, labels: List<String>, defaultIndex: Int) {
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, listOf("Seleziona...") + labels)
            .apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        spinner.setSelection(defaultIndex + 1) // default assente (-1) → "Seleziona..."
    }

    // ---- Avvio ----

    private fun start() {
        if (starting) return
        val user = session.getUserName()
        val place = placeIds.getOrNull(binding.spinnerPlace.selectedItemPosition - 1)
        val zone = zoneIds.getOrNull(binding.spinnerZone.selectedItemPosition - 1)
        val code = binding.etChecklistCode.text.toString().trim()
        val noChecklist = binding.btnNoChecklist.isChecked
        when {
            user.isNullOrBlank() -> return toast("Utente non identificato: rifai il login")
            placeIds.isEmpty() || zoneIds.isEmpty() -> {
                loadDestinations()
                return toast("Caricamento di luoghi e zone in corso, riprova")
            }
            !noChecklist && code.isEmpty() -> return toast("Inserisci il codice checklist o attiva No Checklist")
            place == null || zone == null -> return toast("Seleziona luogo e zona di destinazione")
        }
        if (noChecklist) return confirmStart(user!!, place!!, zone!!, null)

        starting = true
        binding.btnStart.isEnabled = false
        lifecycleScope.launch {
            try {
                val response = api.getShippingChecklist(code)
                val checklist = response.body()
                when {
                    response.code() == 404 -> toast("Checklist non trovata: $code")
                    !response.isSuccessful || checklist == null ->
                        toast("Impossibile verificare la checklist: errore server ${response.code()}")
                    checklist.mode == null -> toast("La checklist ${checklist.chk_code} è vuota")
                    else -> confirmStart(user!!, place!!, zone!!, checklist)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Impossibile verificare la checklist: ${e.message}")
            } finally {
                starting = false
                binding.btnStart.isEnabled = true
            }
        }
    }

    private fun confirmStart(user: String, place: String, zone: String, checklist: ShippingChecklistResponse?) {
        val control = if (checklist == null) "Nessuna checklist: letture senza controllo"
        else "Checklist: ${checklist.chk_code}\nControllo per ${checklist.mode?.uppercase()}, attesi: ${checklist.total_expected}"
        AlertDialog.Builder(this)
            .setTitle("Confermi la destinazione?")
            .setMessage("Luogo: $place\nZona: $zone\n\n$control")
            .setPositiveButton("Conferma") { _, _ ->
                scanSession.launch(Intent(this, LettureSessionActivity::class.java).apply {
                    putExtra(LettureSessionActivity.EXTRA_SHIPPING, true)
                    putExtra("USER_ID", user)
                    putExtra("READING_MODE", "transfer")
                    putExtra("CHECKLIST_MODE", checklist?.mode ?: "none")
                    putExtra("CHECKLIST_CODE", checklist?.chk_code)
                    putExtra("DEST_PLACE_ID", place)
                    putExtra("DEST_ZONE_ID", zone)
                })
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    // ---- Ciclo di vita ----

    override fun onResume() {
        super.onResume()
        barcodeInput.onResume()
        lifecycleScope.launch(Dispatchers.IO) { rfidManager.setTransmitPower(power()) }
    }

    override fun onPause() {
        barcodeInput.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        barcodeInput.disconnect()
        rfidManager.disconnect()
    }

    @Deprecated("Richiesto da IntentIntegrator")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result == null) super.onActivityResult(requestCode, resultCode, data)
        else result.contents?.let { binding.etChecklistCode.setText(it.trim()) }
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
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) connectReader()
        else toast("Permessi Bluetooth necessari per usare il lettore")
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 100
    }
}
