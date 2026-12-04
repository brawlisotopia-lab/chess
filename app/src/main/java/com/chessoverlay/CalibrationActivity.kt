package com.chessoverlay

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.chessoverlay.databinding.ActivityCalibrationBinding

class CalibrationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCalibrationBinding
    private lateinit var prefs: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCalibrationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PreferencesManager(this)
        val metrics = resources.displayMetrics
        binding.calibrationView.boardRect = prefs.getBoardRect(metrics.widthPixels, metrics.heightPixels)

        binding.btnSaveCalibration.setOnClickListener {
            prefs.saveBoardRect(binding.calibrationView.boardRect)
            finish()
        }

        binding.btnCancelCalibration.setOnClickListener {
            finish()
        }
    }
}
