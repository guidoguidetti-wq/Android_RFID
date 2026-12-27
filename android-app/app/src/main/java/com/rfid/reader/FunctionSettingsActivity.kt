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
        val isEncodingScan = function == SettingsManager.FUNCTION_ENCODING_SCAN

        binding.btnBack.setOnClickListener { finish() }
        binding.tvTitle.text = if (isEncodingScan) "Encoding Scan Settings" else "Tag Info Settings"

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

        binding.layoutAutoEncode.visibility = if (isEncodingScan) View.VISIBLE else View.GONE
        binding.switchAutoEncode.isChecked = settings.isAutoEncode()
        binding.switchAutoEncode.setOnCheckedChangeListener { _, checked -> settings.setAutoEncode(checked) }
    }

    companion object {
        private const val EXTRA_FUNCTION = "FUNCTION"

        fun intent(context: Context, function: String): Intent =
            Intent(context, FunctionSettingsActivity::class.java).putExtra(EXTRA_FUNCTION, function)
    }
}
