package com.swaracontrol.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.swaracontrol.app.data.AppPreferences
import com.swaracontrol.app.databinding.ActivityMainBinding
import com.swaracontrol.app.service.OverlayVoiceService
import com.swaracontrol.app.service.VoiceAccessibilityService
import com.swaracontrol.app.voice.CommandExecutor
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AppPreferences
    private lateinit var executor: CommandExecutor

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val historyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshHistory()
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshStatus()
    }

    private val callPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshStatus()
    }

    private val voiceTestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                binding.etTestCommand.setText(spoken)
                runCommand(spoken)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        prefs = AppPreferences(this)
        executor = CommandExecutor(this)
        tts = TextToSpeech(this, this)

        setupControls()
        refreshStatus()
        refreshHistory()
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(OverlayVoiceService.ACTION_HISTORY_UPDATED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(historyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(historyReceiver, filter)
        }
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(historyReceiver)
        } catch (_: Exception) {
            // Not registered
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshHistory()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale.forLanguageTag(prefs.languageTag)
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun setupControls() {
        // Restore language, TTS & wake word preference
        if (prefs.languageTag == AppPreferences.LANG_ENGLISH) {
            binding.rbEnglish.isChecked = true
        } else {
            binding.rbTelugu.isChecked = true
        }
        binding.switchTts.isChecked = prefs.ttsEnabled
        binding.switchWakeWord.isChecked = prefs.wakeWordEnabled

        binding.rgLanguage.setOnCheckedChangeListener { _, checkedId ->
            prefs.languageTag = if (checkedId == R.id.rbEnglish) {
                AppPreferences.LANG_ENGLISH
            } else {
                AppPreferences.LANG_TELUGU
            }
            if (ttsReady) {
                tts?.language = Locale.forLanguageTag(prefs.languageTag)
            }
            notifyOverlaySettingsChanged()
        }

        binding.switchTts.setOnCheckedChangeListener { _, isChecked ->
            prefs.ttsEnabled = isChecked
            notifyOverlaySettingsChanged()
        }

        binding.switchWakeWord.setOnCheckedChangeListener { _, isChecked ->
            prefs.wakeWordEnabled = isChecked
            notifyOverlaySettingsChanged()
        }

        binding.btnGrantMic.setOnClickListener {
            val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            micPermissionLauncher.launch(permissions.toTypedArray())
        }

        binding.btnGrantOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        binding.btnGrantAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(
                this,
                "\"SwaraControl వాయిస్ కంట్రోల్\" ఎంచుకుని ఆన్ చేయండి",
                Toast.LENGTH_LONG
            ).show()
        }

        binding.btnGrantCall.setOnClickListener {
            callPermissionLauncher.launch(
                arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS)
            )
        }

        binding.btnToggleOverlay.setOnClickListener {
            if (OverlayVoiceService.isRunning) {
                OverlayVoiceService.stop(this)
                binding.root.postDelayed({ refreshStatus() }, 250L)
            } else {
                startOverlayIfReady()
            }
        }

        binding.btnRunTestCommand.setOnClickListener {
            val cmd = binding.etTestCommand.text?.toString()?.trim().orEmpty()
            if (cmd.isNotEmpty()) {
                runCommand(cmd)
            } else {
                Toast.makeText(this, "దయచేసి ఏదైనా కమాండ్ టైప్ చేయండి", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnVoiceTest.setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs.languageTag)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "కమాండ్ చెప్పండి (Speak command)")
            }
            try {
                voiceTestLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "ఈ ఫోన్‌లో Speech Recognition లేదు", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnClearHistory.setOnClickListener {
            prefs.clearHistory()
            refreshHistory()
        }
    }

    private fun startOverlayIfReady() {
        if (!hasMicPermission()) {
            Toast.makeText(this, "ముందుగా మైక్రోఫోన్ అనుమతి ఇవ్వండి", Toast.LENGTH_SHORT).show()
            binding.btnGrantMic.performClick()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "ముందుగా Display over other apps ఆన్ చేయండి", Toast.LENGTH_SHORT).show()
            binding.btnGrantOverlay.performClick()
            return
        }
        if (!VoiceAccessibilityService.isEnabled(this)) {
            Toast.makeText(
                this,
                "గమనిక: పూర్తి స్క్రీన్ కంట్రోల్ కోసం Accessibility కూడా ఆన్ చేయండి",
                Toast.LENGTH_LONG
            ).show()
        }

        OverlayVoiceService.start(this)
        binding.root.postDelayed({ refreshStatus() }, 300L)
    }

    private fun runCommand(rawText: String) {
        val result = executor.execute(rawText)
        val localized = result.localized(prefs.languageTag)
        binding.tvLastResult.text = "ఫలితం: $localized"
        binding.tvLastResult.setTextColor(
            ContextCompat.getColor(
                this,
                if (result.success) R.color.status_ok else R.color.status_danger
            )
        )
        prefs.addHistory(rawText, localized)
        refreshHistory()
        if (prefs.ttsEnabled && ttsReady) {
            tts?.language = Locale.forLanguageTag(prefs.languageTag)
            tts?.speak(localized, TextToSpeech.QUEUE_FLUSH, null, "test_reply")
        }
    }

    private fun refreshStatus() {
        val micOk = hasMicPermission()
        binding.tvMicStatus.text = if (micOk) "✓ అనుమతి ఇచ్చారు" else "అనుమతి అవసరం"
        binding.tvMicStatus.setTextColor(ContextCompat.getColor(this, if (micOk) R.color.status_ok else R.color.status_warn))
        binding.btnGrantMic.isEnabled = !micOk

        val overlayOk = Settings.canDrawOverlays(this)
        binding.tvOverlayStatus.text = if (overlayOk) "✓ ఆన్‌లో ఉంది" else "అనుమతి అవసరం"
        binding.tvOverlayStatus.setTextColor(ContextCompat.getColor(this, if (overlayOk) R.color.status_ok else R.color.status_warn))

        val accConnected = VoiceAccessibilityService.isConnected()
        val accInSettings = VoiceAccessibilityService.isEnabledInSettings(this)
        when {
            accConnected -> {
                binding.tvAccessibilityStatus.text = "✓ కనెక్ట్ అయింది (సిద్ధంగా ఉంది)"
                binding.tvAccessibilityStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            }
            accInSettings -> {
                binding.tvAccessibilityStatus.text = "⚠ డిస్‌కనెక్ట్ అయింది — OFF చేసి మళ్లీ ON చేయండి"
                binding.tvAccessibilityStatus.setTextColor(ContextCompat.getColor(this, R.color.status_danger))
            }
            else -> {
                binding.tvAccessibilityStatus.text = "ఆన్ చేయాల్సి ఉంది"
                binding.tvAccessibilityStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            }
        }

        val callOk = hasCallAndContactsPermission()
        binding.tvCallStatus.text = if (callOk) "✓ అనుమతి ఇచ్చారు" else "వాయిస్ కాల్స్ కోసం (Optional)"
        binding.tvCallStatus.setTextColor(ContextCompat.getColor(this, if (callOk) R.color.status_ok else R.color.text_secondary))
        binding.btnGrantCall.isEnabled = !callOk

        val running = OverlayVoiceService.isRunning
        binding.tvServiceStatus.text = getString(if (running) R.string.status_running else R.string.status_stopped)
        binding.btnToggleOverlay.text = getString(if (running) R.string.btn_stop_service else R.string.btn_start_service)
    }

    private fun refreshHistory() {
        val items = prefs.getHistory()
        binding.tvHistory.text = if (items.isEmpty()) {
            "ఇంకా కమాండ్స్ ఏవీ ఇవ్వలేదు."
        } else {
            items.joinToString("\n")
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun notifyOverlaySettingsChanged() {
        if (OverlayVoiceService.isRunning) {
            sendBroadcast(Intent(OverlayVoiceService.ACTION_SETTINGS_UPDATED).setPackage(packageName))
        }
    }

    private fun hasCallAndContactsPermission(): Boolean {
        val call = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        val contacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        return call && contacts
    }
}
