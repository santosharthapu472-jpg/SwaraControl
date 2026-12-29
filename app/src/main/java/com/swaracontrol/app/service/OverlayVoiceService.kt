package com.swaracontrol.app.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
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
import java.util.Locale
import kotlin.math.abs

/**
 * Foreground service that renders a draggable floating microphone bubble over all apps
 * and runs Android SpeechRecognizer on tap to control the phone via voice.
 */
class OverlayVoiceService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: AppPreferences
    private lateinit var executor: CommandExecutor

    private var overlayView: View? = null
    private var ivMic: ImageView? = null
    private var tvStatus: TextView? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isListening = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideStatusRunnable = Runnable { tvStatus?.visibility = View.GONE }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = AppPreferences(this)
        executor = CommandExecutor(this)
        tts = TextToSpeech(this, this)

        createNotificationChannel()
        startForegroundNotification()

        if (Settings.canDrawOverlays(this)) {
            setupOverlayView()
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
            updateTtsLanguage()
        }
    }

    private fun updateTtsLanguage() {
        if (!ttsReady) return
        val locale = Locale.forLanguageTag(prefs.languageTag)
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale("en", "IN"))
        }
    }

    private fun speakIfEnabled(message: String) {
        if (prefs.ttsEnabled && ttsReady) {
            updateTtsLanguage()
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "swara_reply")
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

    private fun startForegroundNotification() {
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

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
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
                        toggleListening()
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

    private fun toggleListening() {
        if (isListening) {
            stopListening()
        } else {
            startListening()
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showStatus("Speech Recognition అందుబాటులో లేదు", 3000L)
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    setListeningUi(true)
                    val prompt = if (prefs.languageTag.startsWith("te")) "వింటున్నాను..." else "Listening..."
                    showStatus(prompt, 0L)
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    setListeningUi(false)
                }

                override fun onError(error: Int) {
                    setListeningUi(false)
                    val msg = if (prefs.languageTag.startsWith("te")) {
                        "మళ్లీ మాట్లాడండి"
                    } else {
                        "Please try again"
                    }
                    showStatus(msg, 2200L)
                }

                override fun onResults(results: Bundle?) {
                    setListeningUi(false)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isEmpty()) {
                        showStatus(if (prefs.languageTag.startsWith("te")) "మాట వినపడలేదు" else "No speech detected", 2200L)
                        return
                    }
                    val result = executor.execute(spoken)
                    val localized = result.localized(prefs.languageTag)
                    prefs.addHistory(spoken, localized)
                    showStatus(localized, 3000L)
                    speakIfEnabled(localized)
                    sendBroadcast(Intent(ACTION_HISTORY_UPDATED).setPackage(packageName))
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!partial.isNullOrBlank()) {
                        showStatus(partial, 0L)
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
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        try {
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            setListeningUi(false)
            showStatus("మైక్ ప్రారంభించలేకపోయాను", 2500L)
        }
    }

    private fun stopListening() {
        speechRecognizer?.stopListening()
        setListeningUi(false)
        tvStatus?.visibility = View.GONE
    }

    private fun setListeningUi(listening: Boolean) {
        isListening = listening
        mainHandler.post {
            ivMic?.setBackgroundResource(if (listening) R.drawable.bg_mic_listening else R.drawable.bg_mic_idle)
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
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        speechRecognizer = null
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
