package com.rfid.reader

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.rfid.reader.adapters.DashboardAdapter
import com.rfid.reader.databinding.ActivityDashboardBinding
import com.rfid.reader.model.DashboardFunction
import com.rfid.reader.utils.SessionManager

class DashboardActivity : AppCompatActivity() {
    private lateinit var binding: ActivityDashboardBinding
    private lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)

        // Verifica login
        if (!sessionManager.isLoggedIn()) {
            android.util.Log.w(TAG, "User not logged in, redirecting to LoginActivity")
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        setupUI()
        setupListeners()
    }

    private fun setupUI() {
        // Mostra nome utente e place details completi
        val userName = sessionManager.getUserName() ?: "User"
        val placeDetails = sessionManager.getPlaceDetails()

        binding.tvUserName.text = userName
        binding.tvUserPlace.text = placeDetails

        android.util.Log.d(TAG, "Dashboard loaded for user: $userName - Place: $placeDetails")
    }

    private fun setupListeners() {
        // Menu hamburger per logout
        binding.btnMenu.setOnClickListener {
            showLogoutDialog()
        }

        val functions = DashboardFunction.visible(sessionManager.getMobileFunctions())
        binding.rvFunctions.adapter = DashboardAdapter(functions, ::open)
        binding.rvFunctions.isVisible = functions.isNotEmpty()
        binding.tvNoFunctions.isVisible = functions.isEmpty()
    }

    private fun open(function: DashboardFunction) {
        android.util.Log.d(TAG, "Opening ${function.label}")
        startActivity(
            when (function) {
                DashboardFunction.LOCATE_TAG -> Intent(this, LocateActivity::class.java)
                DashboardFunction.TAG_INFO -> Intent(this, TagInfoActivity::class.java)
                DashboardFunction.INVENTORY -> Intent(this, InventoryListActivity::class.java)
                DashboardFunction.SETTINGS -> Intent(this, SettingsActivity::class.java)
                DashboardFunction.LETTURE -> Intent(this, LettureActivity::class.java)
                DashboardFunction.SHIPPING -> Intent(this, ShippingActivity::class.java)
                DashboardFunction.ENCODING_SCAN -> EncodingScanActivity.intent(this, writeMode = false)
                DashboardFunction.ENCODING_WRITE -> EncodingScanActivity.intent(this, writeMode = true)
                DashboardFunction.ENCODING_BARCODE -> Intent(this, EncodingBarcodeActivity::class.java)
            }
        )
    }

    private fun showLogoutDialog() {
        AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage("Vuoi effettuare il logout?")
            .setPositiveButton("Sì") { _, _ ->
                performLogout()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun performLogout() {
        android.util.Log.d(TAG, "User logged out")
        sessionManager.logout()

        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    override fun onBackPressed() {
        // Mostra dialog di conferma logout invece di tornare indietro
        showLogoutDialog()
    }

    companion object {
        private const val TAG = "DashboardActivity"
    }
}
