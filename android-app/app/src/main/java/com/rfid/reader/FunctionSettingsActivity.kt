package com.rfid.reader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import com.rfid.reader.databinding.ActivityFunctionSettingsBinding
import com.rfid.reader.utils.SettingsManager

/** Impostazioni valide per una sola funzione. Ogni modifica è salvata subito e resta memorizzata. */
class FunctionSettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityFunctionSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val settings = SettingsManager(this)
        val function = intent.getStringExtra(EXTRA_FUNCTION) ?: SettingsManager.FUNCTION_TAG_INFO
        val isEncoding = function == SettingsManager.FUNCTION_ENCODING_SCAN ||
            function == SettingsManager.FUNCTION_ENCODING_WRITE

        binding.btnBack.setOnClickListener { finish() }
        binding.tvTitle.text = when (function) {
            SettingsManager.FUNCTION_ENCODING_SCAN -> "Encoding Scan Settings"
            SettingsManager.FUNCTION_ENCODING_WRITE -> "Encoding Write Settings"
            SettingsManager.FUNCTION_LETTURE -> "Letture Settings"
            SettingsManager.FUNCTION_SHIPPING -> "Shipping Settings"
            else -> "Tag Info Settings"
        }

        val min = SettingsManager.MIN_POWER
        val step = SettingsManager.POWER_STEP
        val power = settings.getFunctionPower(function)
        binding.tvPowerMin.text = min.toString()
        binding.tvPowerMax.text = SettingsManager.MAX_POWER.toString()
        binding.tvPowerValue.text = power.toString()
        binding.seekBarPower.max = (SettingsManager.MAX_POWER - min) / step
        binding.seekBarPower.progress = (power - min) / step
        binding.seekBarPower.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = min + progress * step
                binding.tvPowerValue.text = value.toString()
                settings.setFunctionPower(function, value)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })

        binding.layoutAutoEncode.visibility = if (isEncoding) View.VISIBLE else View.GONE
        binding.switchAutoEncode.isChecked = settings.isAutoEncode(function)
        binding.switchAutoEncode.setOnCheckedChangeListener { _, checked -> settings.setAutoEncode(function, checked) }
    }

    companion object {
        private const val EXTRA_FUNCTION = "FUNCTION"

        fun intent(context: Context, function: String): Intent =
            Intent(context, FunctionSettingsActivity::class.java).putExtra(EXTRA_FUNCTION, function)
    }
}
