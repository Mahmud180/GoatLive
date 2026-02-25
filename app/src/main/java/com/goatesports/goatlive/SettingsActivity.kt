package com.goatesports.goatlive

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.goatesports.goatlive.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: StreamPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = "Stream Settings"
        }

        prefs = StreamPreferences(this)
        loadCurrentSettings()
        setupListeners()
        updateBitrateDisplay()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            saveAndExit()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        saveAndExit()
    }

    // ── Load saved settings into UI ──────────────────────────────────────────

    private fun loadCurrentSettings() {
        binding.etStreamUrl.setText(prefs.getStreamUrl())

        when (prefs.getResolution()) {
            StreamPreferences.RES_480P  -> binding.rb480p.isChecked  = true
            StreamPreferences.RES_1080P -> binding.rb1080p.isChecked = true
            else                        -> binding.rb720p.isChecked  = true
        }

        when (prefs.getNetworkQuality()) {
            StreamPreferences.NET_WEAK -> binding.rbNetWeak.isChecked   = true
            StreamPreferences.NET_GOOD -> binding.rbNetGood.isChecked   = true
            else                       -> binding.rbNetNormal.isChecked = true
        }
    }

    // ── Listeners ────────────────────────────────────────────────────────────

    private fun setupListeners() {
        binding.rgResolution.setOnCheckedChangeListener { _, _ -> updateBitrateDisplay() }
        binding.rgNetwork.setOnCheckedChangeListener { _, _ -> updateBitrateDisplay() }
        binding.btnSave.setOnClickListener { saveAndExit() }

        // Live URL validation hint as user types
        binding.etStreamUrl.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString() ?: ""
                when {
                    text.isEmpty()              -> binding.tvUrlHint.text = ""
                    !text.startsWith("rtmp://") -> binding.tvUrlHint.text = "⚠ URL must start with rtmp://"
                    !text.contains("/live/")    -> binding.tvUrlHint.text = "⚠ URL should contain /live/ before your name"
                    else -> {
                        // Extract and show the stream key from the URL for confirmation
                        val key = text.substringAfterLast("/")
                        if (key.isNotEmpty()) {
                            binding.tvUrlHint.text = "✓ Stream key: $key"
                        } else {
                            binding.tvUrlHint.text = "⚠ Add your name at the end"
                        }
                    }
                }
            }
        })
    }

    // ── Bitrate display ──────────────────────────────────────────────────────

    private fun updateBitrateDisplay() {
        val res = getSelectedResolution()
        val net = getSelectedNetwork()
        val kbps = StreamPreferences.bitrateFor(res, net) / 1000

        val resLabel = when (res) {
            StreamPreferences.RES_480P  -> "480p (854×480)"
            StreamPreferences.RES_1080P -> "1080p (1920×1080)"
            else                        -> "720p (1280×720)"
        }
        val netLabel = when (net) {
            StreamPreferences.NET_WEAK -> "Weak"
            StreamPreferences.NET_GOOD -> "Good"
            else                       -> "Normal"
        }

        binding.tvBitrateInfo.text = "$resLabel · $netLabel network → $kbps kbps"
    }

    private fun getSelectedResolution(): String = when {
        binding.rb480p.isChecked  -> StreamPreferences.RES_480P
        binding.rb1080p.isChecked -> StreamPreferences.RES_1080P
        else                      -> StreamPreferences.RES_720P
    }

    private fun getSelectedNetwork(): String = when {
        binding.rbNetWeak.isChecked -> StreamPreferences.NET_WEAK
        binding.rbNetGood.isChecked -> StreamPreferences.NET_GOOD
        else                        -> StreamPreferences.NET_NORMAL
    }

    // ── Save ─────────────────────────────────────────────────────────────────

    private fun saveAndExit() {
        val streamUrl = binding.etStreamUrl.text?.toString()?.trim() ?: ""

        if (streamUrl.isNotEmpty() && !streamUrl.startsWith("rtmp://")) {
            Toast.makeText(this, "URL must start with rtmp://", Toast.LENGTH_LONG).show()
            return
        }

        prefs.saveStreamUrl(streamUrl)
        prefs.saveResolution(getSelectedResolution())
        prefs.saveNetworkQuality(getSelectedNetwork())

        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
        finish()
    }
}
