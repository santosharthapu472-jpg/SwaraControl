package com.swaracontrol.app.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.swaracontrol.app.MainActivity
import com.swaracontrol.app.R
import com.swaracontrol.app.data.AppPreferences
import com.swaracontrol.app.voice.CommandExecutor
import com.swaracontrol.app.voice.WakeWordDetector
import java.util.Locale
import kotlin.math.abs

/**
 * Foreground service hosting the draggable floating mic bubble.
 * Supports both manual tap-to-speak and continuous "హే స్వర" / "Hey Swara"
 * wake-word standby listening via Android's built-in SpeechRecognizer.
 */
class OverlayVoiceService : Service(), TextToSpeech.OnInitListener {

    private enum class MicMode {
        IDLE,
        WAKE_STANDBY,
        COMMAND_ACTIVE
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: AppPreferences
    private lateinit var executor: CommandExecutor

    private var overlayView: View? = null
    private var ivMic: ImageView? = null
    private var tvStatus: TextView? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsSpeaking = false
    private var destroyed = false

    private var micMode: MicMode = MicMode.IDLE
    private var activeSessionMode: MicMode = MicMode.IDLE
    private var pendingAfterTts: MicMode? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideStatusRunnable = Runnable { tvStatus?.visibility = View.GONE }
    private var restartRunnable: Runnable? = null
    private var ttsFallbackRunnable: Runnable? = null

    private val settingsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            onSettingsChanged()
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate() {
        super.onCreate()
        isRunning = true
        destroyed = false
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = AppPreferences(this)
        executor = CommandExecutor(this)
        tts = TextToSpeech(this, this)

        val filter = IntentFilter(ACTION_SETTINGS_UPDATED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(settingsReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(settingsReceiver, filter)
        }

        createNotificationChannel()
        startForegroundNotification()

        if (Settings.canDrawOverlays(this)) {
            setupOverlayView()
            if (prefs.wakeWordEnabled) {
                showStatus(
                    if (isTelugu()) "\"హే స్వర\" కోసం వింటున్నాను" else "Listening for \"Hey Swara\"",
                    2800L
                )
                scheduleListen(MicMode.WAKE_STANDBY, 500L)
            }
        } else {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    ttsSpeaking = true
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post { handleTtsFinished() }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { handleTtsFinished() }
                }
            })
            updateTtsLanguage()
        }
    }

    private fun handleTtsFinished() {
        ttsSpeaking = false
        ttsFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        ttsFallbackRunnable = null
        val next = pendingAfterTts
        pendingAfterTts = null
        if (next != null && !destroyed) {
            scheduleListen(next, 250L)
        }
    }

    private fun onSettingsChanged() {
        if (ttsReady) updateTtsLanguage()
        if (prefs.wakeWordEnabled) {
            if (micMode == MicMode.IDLE && !ttsSpeaking) {
                showStatus(
                    if (isTelugu()) "\"హే స్వర\" ఆన్ అయింది" else "\"Hey Swara\" active",
                    2200L
                )
                scheduleListen(MicMode.WAKE_STANDBY, 300L)
            }
        } else {
            if (micMode == MicMode.WAKE_STANDBY) {
                cancelPendingRestart()
                destroyRecognizer()
                setMicModeUi(MicMode.IDLE)
                showStatus(
                    if (isTelugu()) "\"హే స్వర\" ఆఫ్ అయింది" else "\"Hey Swara\" off",
                    1800L
                )
            }
        }
        updateNotification()
    }

    private fun isTelugu(): Boolean = prefs.languageTag.startsWith("te", ignoreCase = true)

    private fun updateTtsLanguage() {
        if (!ttsReady) return
        val locale = Locale.forLanguageTag(prefs.languageTag)
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale("en", "IN"))
        }
    }

    private fun speakThen(message: String, nextMode: MicMode?) {
        if (prefs.ttsEnabled && ttsReady) {
            updateTtsLanguage()
            destroyRecognizer()
            ttsSpeaking = true
            pendingAfterTts = nextMode
            val utteranceId = "swara_${System.currentTimeMillis()}"
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, utteranceId)

            // Safety fallback in case TTS engine never delivers onDone
            ttsFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
            val fallback = Runnable {
                if (ttsSpeaking) {
                    handleTtsFinished()
                }
            }
            ttsFallbackRunnable = fallback
            mainHandler.postDelayed(fallback, 4500L)
        } else if (nextMode != null) {
            scheduleListen(nextMode, 350L)
        }
    }

    private fun gentleVibrate() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                mgr.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(70L)
            }
        } catch (_: Exception) {
            // Optional haptic feedback
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayVoiceService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val body = if (prefs.wakeWordEnabled) {
            "\"హే స్వర\" అని పిలవండి లేదా మైక్ బటన్ ట్యాప్ చేయండి"
        } else {
            getString(R.string.notif_text)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(body)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    private fun startForegroundNotification() {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), serviceType)
    }

    private fun updateNotification() {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIFICATION_ID, buildNotification())
    }

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    private fun setupOverlayView() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_mic, null)
        ivMic = view.findViewById(R.id.ivFloatingMic)
        tvStatus = view.findViewById(R.id.tvOverlayStatus)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - 220
            y = resources.displayMetrics.heightPixels / 2
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var downTime = 0L
        var isDragging = false

        val longPressRunnable = Runnable {
            if (!isDragging) {
                val open = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(open)
            }
        }

        ivMic?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    downTime = System.currentTimeMillis()
                    isDragging = false
                    mainHandler.postDelayed(longPressRunnable, 650L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) {
                        isDragging = true
                        mainHandler.removeCallbacks(longPressRunnable)
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    val duration = System.currentTimeMillis() - downTime
                    if (!isDragging && duration < 600L) {
                        handleMicTap()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    true
                }

                else -> false
            }
        }

        overlayView = view
        windowManager.addView(view, params)
    }

    private fun handleMicTap() {
        cancelPendingRestart()
        tts?.stop()
        ttsSpeaking = false
        pendingAfterTts = null

        if (micMode == MicMode.COMMAND_ACTIVE) {
            destroyRecognizer()
            if (prefs.wakeWordEnabled) {
                scheduleListen(MicMode.WAKE_STANDBY, 300L)
            } else {
                setMicModeUi(MicMode.IDLE)
                tvStatus?.visibility = View.GONE
            }
        } else {
            gentleVibrate()
            startListening(MicMode.COMMAND_ACTIVE)
        }
    }

    private fun cancelPendingRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun scheduleListen(targetMode: MicMode, delayMs: Long) {
        if (destroyed) return
        if (targetMode == MicMode.WAKE_STANDBY && !prefs.wakeWordEnabled) {
            setMicModeUi(MicMode.IDLE)
            return
        }
        cancelPendingRestart()
        setMicModeUi(targetMode)
        val task = Runnable {
            if (!destroyed && !ttsSpeaking) {
                startListening(targetMode)
            }
        }
        restartRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
            // Ignore cleanup exceptions on OEM ROMs
        }
        speechRecognizer = null
    }

    private fun startListening(mode: MicMode) {
        if (destroyed) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showStatus("Speech Recognition అందుబాటులో లేదు", 3000L)
            setMicModeUi(MicMode.IDLE)
            return
        }

        cancelPendingRestart()
        destroyRecognizer()
        activeSessionMode = mode
        setMicModeUi(mode)

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (activeSessionMode == MicMode.COMMAND_ACTIVE) {
                        val prompt = if (isTelugu()) "చెప్పండి..." else "Listening..."
                        showStatus(prompt, 0L)
                    }
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (destroyed) return
                    if (activeSessionMode == MicMode.WAKE_STANDBY && prefs.wakeWordEnabled) {
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            setMicModeUi(MicMode.IDLE)
                            showStatus("మైక్ అనుమతి అవసరం", 3000L)
                            return
                        }
                        val backoffMs = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 650L
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                            SpeechRecognizer.ERROR_CLIENT -> 1500L
                            else -> 3000L
                        }
                        scheduleListen(MicMode.WAKE_STANDBY, backoffMs)
                    } else {
                        val msg = if (isTelugu()) "మళ్లీ మాట్లాడండి" else "Please try again"
                        showStatus(msg, 2000L)
                        if (prefs.wakeWordEnabled) {
                            scheduleListen(MicMode.WAKE_STANDBY, 1200L)
                        } else {
                            setMicModeUi(MicMode.IDLE)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (destroyed) return
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()

                    if (activeSessionMode == MicMode.WAKE_STANDBY) {
                        handleWakeTranscript(matches)
                    } else {
                        handleActiveCommand(matches)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (destroyed) return
                    val partials = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val first = partials.firstOrNull().orEmpty()

                    if (activeSessionMode == MicMode.COMMAND_ACTIVE && first.isNotBlank()) {
                        showStatus(first, 0L)
                    } else if (activeSessionMode == MicMode.WAKE_STANDBY) {
                        // Fast visual cue when user says "హే స్వర"
                        val wakeHit = partials.firstNotNullOfOrNull { WakeWordDetector.detect(it) }
                        if (wakeHit != null) {
                            setMicModeUi(MicMode.COMMAND_ACTIVE)
                            val label = if (isTelugu()) "చెప్పండి..." else "Listening..."
                            showStatus(label, 0L)
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs.languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, prefs.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            if (mode == MicMode.WAKE_STANDBY) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }
        }

        try {
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            if (mode == MicMode.WAKE_STANDBY && prefs.wakeWordEnabled) {
                scheduleListen(MicMode.WAKE_STANDBY, 1800L)
            } else {
                setMicModeUi(MicMode.IDLE)
                showStatus("మైక్ ప్రారంభించలేకపోయాను", 2500L)
            }
        }
    }

    private fun handleWakeTranscript(candidates: List<String>) {
        val wakeMatch = candidates.firstNotNullOfOrNull { WakeWordDetector.detect(it) }
        if (wakeMatch == null) {
            if (prefs.wakeWordEnabled) {
                scheduleListen(MicMode.WAKE_STANDBY, 550L)
            } else {
                setMicModeUi(MicMode.IDLE)
            }
            return
        }

        gentleVibrate()

        val inlineCandidates = candidates.mapNotNull { candidate ->
            val match = WakeWordDetector.detect(candidate)
            if (match != null && match.hasInlineCommand) match.remainingCommand else null
        }

        if (inlineCandidates.isNotEmpty()) {
            // Single-sentence command: e.g., "హే స్వర యూట్యూబ్ ఆన్ చేసి స్క్రోల్ చెయ్యి"
            executeCandidatesAndReport(inlineCandidates)
        } else {
            // Standalone "హే స్వర": wake up and listen for the next command
            val prompt = if (isTelugu()) "చెప్పండి..." else "Yes, listening..."
            setMicModeUi(MicMode.COMMAND_ACTIVE)
            showStatus(prompt, 0L)
            val reply = if (isTelugu()) "చెప్పండి" else "Listening"
            speakThen(reply, MicMode.COMMAND_ACTIVE)
        }
    }

    private fun handleActiveCommand(candidates: List<String>) {
        if (candidates.isEmpty()) {
            showStatus(if (isTelugu()) "మాట వినపడలేదు" else "No speech detected", 2000L)
            if (prefs.wakeWordEnabled) {
                scheduleListen(MicMode.WAKE_STANDBY, 800L)
            } else {
                setMicModeUi(MicMode.IDLE)
            }
            return
        }

        // Strip "హే స్వర" if repeated inside active mode across any candidate
        val cleanedCandidates = mutableListOf<String>()
        var sawOnlyWake = false
        for (raw in candidates) {
            val wake = WakeWordDetector.detect(raw)
            if (wake != null) {
                if (wake.hasInlineCommand) {
                    cleanedCandidates.add(wake.remainingCommand)
                } else {
                    sawOnlyWake = true
                }
            } else {
                cleanedCandidates.add(raw)
            }
        }

        if (cleanedCandidates.isEmpty() && sawOnlyWake) {
            showStatus(if (isTelugu()) "చెప్పండి..." else "Listening...", 0L)
            scheduleListen(MicMode.COMMAND_ACTIVE, 300L)
            return
        }

        executeCandidatesAndReport(cleanedCandidates)
    }

    private fun executeCandidatesAndReport(candidates: List<String>) {
        val (matchedText, chain) = executor.resolveBestChain(candidates)
        val commands = chain.ifEmpty { listOf(com.swaracontrol.app.voice.VoiceCommand.Unknown(matchedText)) }
        executeStepChain(matchedText, commands, index = 0, messages = mutableListOf())
    }

    private fun executeStepChain(
        spokenText: String,
        commands: List<com.swaracontrol.app.voice.VoiceCommand>,
        index: Int,
        messages: MutableList<String>
    ) {
        if (destroyed || index >= commands.size) {
            val summary = messages.joinToString(" → ")
            prefs.addHistory(spokenText, summary)
            showStatus(summary, 3200L)
            sendBroadcast(Intent(ACTION_HISTORY_UPDATED).setPackage(packageName))

            val nextMode = if (prefs.wakeWordEnabled) MicMode.WAKE_STANDBY else MicMode.IDLE
            if (nextMode == MicMode.IDLE) {
                setMicModeUi(MicMode.IDLE)
                speakThen(summary, null)
            } else {
                speakThen(summary, MicMode.WAKE_STANDBY)
            }
            return
        }

        val currentCmd = commands[index]
        val result = executor.executeCommand(currentCmd)
        val localized = result.localized(prefs.languageTag)
        messages.add(localized)

        val hasNext = index + 1 < commands.size
        if (hasNext && result.success) {
            showStatus(localized, 0L)
            val delayMs = when (currentCmd) {
                is com.swaracontrol.app.voice.VoiceCommand.OpenApp,
                is com.swaracontrol.app.voice.VoiceCommand.OpenSettings,
                is com.swaracontrol.app.voice.VoiceCommand.WebSearch -> 1900L
                else -> 650L
            }
            mainHandler.postDelayed({
                executeStepChain(spokenText, commands, index + 1, messages)
            }, delayMs)
        } else {
            executeStepChain(spokenText, commands, commands.size, messages)
        }
    }

    private fun setMicModeUi(mode: MicMode) {
        micMode = mode
        mainHandler.post {
            val bg = when (mode) {
                MicMode.IDLE -> R.drawable.bg_mic_idle
                MicMode.WAKE_STANDBY -> R.drawable.bg_mic_standby
                MicMode.COMMAND_ACTIVE -> R.drawable.bg_mic_listening
            }
            ivMic?.setBackgroundResource(bg)
        }
    }

    private fun showStatus(text: String, autoHideMs: Long) {
        mainHandler.post {
            mainHandler.removeCallbacks(hideStatusRunnable)
            tvStatus?.text = text
            tvStatus?.visibility = View.VISIBLE
            if (autoHideMs > 0L) {
                mainHandler.postDelayed(hideStatusRunnable, autoHideMs)
            }
        }
    }

    override fun onDestroy() {
        destroyed = true
        isRunning = false
        cancelPendingRestart()
        ttsFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        mainHandler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(settingsReceiver)
        } catch (_: Exception) {
            // Not registered
        }
        destroyRecognizer()
        tts?.stop()
        tts?.shutdown()
        tts = null
        overlayView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
                // Already detached
            }
        }
        overlayView = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "swara_voice_service_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.swaracontrol.app.ACTION_STOP_OVERLAY"
        const val ACTION_HISTORY_UPDATED = "com.swaracontrol.app.ACTION_HISTORY_UPDATED"
        const val ACTION_SETTINGS_UPDATED = "com.swaracontrol.app.ACTION_SETTINGS_UPDATED"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, OverlayVoiceService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayVoiceService::class.java))
        }
    }
}
