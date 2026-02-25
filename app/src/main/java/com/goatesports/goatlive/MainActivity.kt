package com.goatesports.goatlive

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.goatesports.goatlive.databinding.ActivityMainBinding
import com.pedro.common.ConnectChecker
import com.pedro.library.rtmp.RtmpCamera2

class MainActivity : AppCompatActivity(), ConnectChecker {

    private lateinit var binding: ActivityMainBinding
    private lateinit var rtmpCamera2: RtmpCamera2
    private lateinit var prefs: StreamPreferences

    private var isStreaming = false
    private var liveSeconds = 0L
    private val liveTimer = Handler(Looper.getMainLooper())
    private val liveTimerRunnable = object : Runnable {
        override fun run() {
            liveSeconds++
            val h = liveSeconds / 3600
            val m = (liveSeconds % 3600) / 60
            val s = liveSeconds % 60
            val timeStr = if (h > 0) "%02d:%02d:%02d".format(h, m, s)
            else       "%02d:%02d".format(m, s)
            binding.tvLiveTimer.text = timeStr
            liveTimer.postDelayed(this, 1000)
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) startCameraPreview()
        else Toast.makeText(this, "Camera and microphone access required.", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = StreamPreferences(this)
        rtmpCamera2 = RtmpCamera2(binding.openGlView, this)
        setupButtons()
        updateStatusUI(StreamStatus.OFFLINE)
    }

    override fun onResume() {
        super.onResume()
        binding.tvResolution.text = prefs.getStreamConfig().resolutionLabel()
        checkPermissionsAndPreview()
    }

    override fun onPause() {
        super.onPause()
        if (!isStreaming && rtmpCamera2.isOnPreview) rtmpCamera2.stopPreview()
    }

    override fun onDestroy() {
        super.onDestroy()
        liveTimer.removeCallbacks(liveTimerRunnable)
        if (isStreaming) rtmpCamera2.stopStream()
        if (rtmpCamera2.isOnPreview) rtmpCamera2.stopPreview()
    }

    private fun checkPermissionsAndPreview() {
        val required = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (required.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) {
            startCameraPreview()
        } else {
            permissionLauncher.launch(required)
        }
    }

    private fun startCameraPreview() {
        if (rtmpCamera2.isOnPreview) return
        val config = prefs.getStreamConfig()
        try {
            rtmpCamera2.startPreview(config.width, config.height)
        } catch (e: Exception) {
            rtmpCamera2.startPreview(1280, 720)
        }
    }

    private fun setupButtons() {
        binding.btnGoLive.setOnClickListener {
            if (isStreaming) handleStopStream() else handleStartStream()
        }
        binding.btnSettings.setOnClickListener {
            if (!isStreaming) startActivity(Intent(this, SettingsActivity::class.java))
            else Toast.makeText(this, "Stop stream before changing settings", Toast.LENGTH_SHORT).show()
        }
        binding.btnFlipCamera.setOnClickListener {
            rtmpCamera2.switchCamera()
        }
    }

    private fun handleStartStream() {
        if (!prefs.isConfigured()) {
            Toast.makeText(this, "Paste your stream URL in Settings first", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }

        val config = prefs.getStreamConfig()
        val videoReady = rtmpCamera2.prepareVideo(config.width, config.height, config.fps, config.bitrate, config.keyframeInterval)
        val audioReady = rtmpCamera2.prepareAudio(128_000, 44100, true)

        if (videoReady && audioReady) {
            updateStatusUI(StreamStatus.CONNECTING)
            rtmpCamera2.startStream(config.fullUrl)
        } else {
            Toast.makeText(this, "Failed to prepare stream. Try a lower resolution.", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleStopStream() {
        rtmpCamera2.stopStream()
        isStreaming = false
        liveTimer.removeCallbacks(liveTimerRunnable)
        liveSeconds = 0L
        updateStatusUI(StreamStatus.OFFLINE)
        val config = prefs.getStreamConfig()
        try { rtmpCamera2.startPreview(config.width, config.height) }
        catch (e: Exception) { rtmpCamera2.startPreview(1280, 720) }
    }

    enum class StreamStatus { OFFLINE, CONNECTING, LIVE }

    private fun updateStatusUI(status: StreamStatus) {
        when (status) {
            StreamStatus.OFFLINE -> {
                binding.btnGoLive.text         = "GO LIVE"
                binding.btnGoLive.isEnabled    = true
                binding.tvStatus.text          = "● OFFLINE"
                binding.tvStatus.setTextColor(getColor(R.color.status_offline))
                binding.livePill.visibility    = View.GONE
                binding.tvLiveTimer.visibility = View.GONE
                binding.tvBitrate.text         = ""
            }
            StreamStatus.CONNECTING -> {
                binding.btnGoLive.text         = "STOP"
                binding.btnGoLive.isEnabled    = true
                binding.tvStatus.text          = "● CONNECTING"
                binding.tvStatus.setTextColor(getColor(R.color.status_connecting))
                binding.livePill.visibility    = View.GONE
                binding.tvLiveTimer.visibility = View.GONE
            }
            StreamStatus.LIVE -> {
                binding.btnGoLive.text         = "STOP"
                binding.btnGoLive.isEnabled    = true
                binding.tvStatus.text          = "● LIVE"
                binding.tvStatus.setTextColor(getColor(R.color.status_live))
                binding.livePill.visibility    = View.VISIBLE
                binding.tvLiveTimer.visibility = View.VISIBLE
            }
        }
    }

    override fun onConnectionStarted(url: String) {}

    override fun onConnectionSuccess() {
        isStreaming = true
        liveSeconds = 0L
        runOnUiThread {
            updateStatusUI(StreamStatus.LIVE)
            liveTimer.post(liveTimerRunnable)
        }
    }

    override fun onConnectionFailed(reason: String) {
        isStreaming = false
        runOnUiThread {
            updateStatusUI(StreamStatus.OFFLINE)
            Toast.makeText(this, "Connection failed: $reason", Toast.LENGTH_LONG).show()
        }
        rtmpCamera2.stopStream()
    }

    override fun onNewBitrate(bitrate: Long) {
        runOnUiThread { binding.tvBitrate.text = "${bitrate / 1000} kbps" }
    }

    override fun onDisconnect() {
        isStreaming = false
        runOnUiThread {
            liveTimer.removeCallbacks(liveTimerRunnable)
            liveSeconds = 0L
            updateStatusUI(StreamStatus.OFFLINE)
            Toast.makeText(this, "Disconnected from server", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onAuthError() {
        runOnUiThread {
            Toast.makeText(this, "Stream key rejected — check your URL", Toast.LENGTH_LONG).show()
        }
    }

    override fun onAuthSuccess() {}
}