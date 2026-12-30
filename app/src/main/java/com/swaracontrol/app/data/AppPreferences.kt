package com.swaracontrol.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var languageTag: String
        get() = prefs.getString(KEY_LANGUAGE, LANG_TELUGU) ?: LANG_TELUGU
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    var ttsEnabled: Boolean
        get() = prefs.getBoolean(KEY_TTS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_TTS_ENABLED, value).apply()

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WORD, value).apply()

    fun addHistory(command: String, result: String) {
        val current = getHistoryMutable()
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        current.add(0, "[$time] \"$command\" → $result")
        while (current.size > MAX_HISTORY) {
            current.removeAt(current.lastIndex)
        }
        val array = JSONArray()
        current.forEach { array.put(it) }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    fun getHistory(): List<String> = getHistoryMutable()

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun getHistoryMutable(): MutableList<String> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return mutableListOf()
        val list = mutableListOf<String>()
        return try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                list.add(array.getString(i))
            }
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    companion object {
        private const val PREFS_NAME = "swara_control_prefs"
        private const val KEY_LANGUAGE = "language_tag"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_HISTORY = "command_history"
        private const val MAX_HISTORY = 15

        const val LANG_TELUGU = "te-IN"
        const val LANG_ENGLISH = "en-IN"
    }
}
