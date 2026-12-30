package com.swaracontrol.app.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.swaracontrol.app.service.VoiceAccessibilityService

/**
 * Executes a parsed [VoiceCommand] against Android system APIs and
 * [VoiceAccessibilityService].
 */
class CommandExecutor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    fun execute(rawInput: String): CommandResult {
        val (spoken, chain) = resolveBestChain(listOf(rawInput))
        val first = chain.firstOrNull() ?: VoiceCommand.Unknown(spoken)
        return executeCommand(first)
    }

    /**
     * Checks all SpeechRecognizer candidates, prefers the first known command chain,
     * and if none match a verb rule, checks whether any candidate directly matches
     * an installed app name on the phone.
     */
    fun resolveBestChain(candidates: List<String>): Pair<String, List<VoiceCommand>> {
        val (bestText, parsedChain) = VoiceCommandParser.parseBestChain(candidates)
        if (parsedChain.any { it !is VoiceCommand.Unknown }) {
            return bestText to parsedChain
        }

        // Fallback: try matching any spoken candidate directly against installed app labels
        for (candidate in candidates) {
            val cleaned = candidate.trim()
            if (cleaned.isEmpty()) continue
            if (findInstalledApp(cleaned) != null) {
                return cleaned to listOf(VoiceCommand.OpenApp(cleaned))
            }
        }

        return bestText to parsedChain
    }

    fun executeCommand(command: VoiceCommand): CommandResult {
        return when (command) {
            VoiceCommand.Back -> requireAccessibility { it.goBack() }
                .toResult("వెనక్కి వెళ్లాను", "Went back")

            VoiceCommand.Home -> requireAccessibility { it.goHome() }
                .toResult("హోమ్ స్క్రీన్‌కు వెళ్లాను", "Opened Home")

            VoiceCommand.Recents -> requireAccessibility { it.openRecents() }
                .toResult("రీసెంట్ యాప్స్ ఓపెన్ చేశాను", "Opened recent apps")

            VoiceCommand.Notifications -> requireAccessibility { it.openNotifications() }
                .toResult("నోటిఫికేషన్లు ఓపెన్ చేశాను", "Opened notifications")

            VoiceCommand.QuickSettings -> requireAccessibility { it.openQuickSettings() }
                .toResult("క్విక్ సెట్టింగ్స్ ఓపెన్ చేశాను", "Opened quick settings")

            VoiceCommand.LockScreen -> requireAccessibility { it.lockScreen() }
                .toResult("స్క్రీన్ లాక్ చేశాను", "Locked screen")

            VoiceCommand.Screenshot -> requireAccessibility { it.takeScreenshot() }
                .toResult("స్క్రీన్ షాట్ తీశాను", "Took screenshot")

            VoiceCommand.PowerDialog -> requireAccessibility { it.openPowerDialog() }
                .toResult("పవర్ మెనూ ఓపెన్ చేశాను", "Opened power menu")

            VoiceCommand.ScrollDown -> requireAccessibility { it.scroll(forward = true) }
                .toResult("కిందికి స్క్రోల్ చేశాను", "Scrolled down")

            VoiceCommand.ScrollUp -> requireAccessibility { it.scroll(forward = false) }
                .toResult("పైకి స్క్రోల్ చేశాను", "Scrolled up")

            VoiceCommand.SwipeLeft -> requireAccessibility { it.swipeLeft() }
                .toResult("ఎడమవైపు స్వైప్ చేశాను", "Swiped left")

            VoiceCommand.SwipeRight -> requireAccessibility { it.swipeRight() }
                .toResult("కుడివైపు స్వైప్ చేశాను", "Swiped right")

            is VoiceCommand.ClickText -> {
                val service = VoiceAccessibilityService.instance
                    ?: return accessibilityMissingResult()
                val ok = service.clickByText(command.label)
                if (ok) {
                    CommandResult(true, "\"${command.label}\" నొక్కాను", "Tapped \"${command.label}\"")
                } else {
                    CommandResult(
                        false,
                        "స్క్రీన్‌పై \"${command.label}\" కనిపించలేదు",
                        "Could not find \"${command.label}\" on screen"
                    )
                }
            }

            is VoiceCommand.TypeText -> {
                val service = VoiceAccessibilityService.instance
                    ?: return accessibilityMissingResult()
                val ok = service.typeIntoFocusedField(command.text)
                if (ok) {
                    CommandResult(true, "టైప్ చేశాను: ${command.text}", "Typed: ${command.text}")
                } else {
                    CommandResult(
                        false,
                        "టైప్ చేయడానికి టెక్స్ట్ బాక్స్ సెలెక్ట్ చేయండి",
                        "Focus a text field before typing"
                    )
                }
            }

            VoiceCommand.VolumeUp -> {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI
                )
                CommandResult(true, "వాల్యూమ్ పెంచాను", "Volume increased")
            }

            VoiceCommand.VolumeDown -> {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                CommandResult(true, "వాల్యూమ్ తగ్గించాను", "Volume decreased")
            }

            VoiceCommand.Mute -> {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_MUTE,
                    AudioManager.FLAG_SHOW_UI
                )
                CommandResult(true, "సౌండ్ మ్యూట్ చేశాను", "Muted audio")
            }

            VoiceCommand.Unmute -> {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_UNMUTE,
                    AudioManager.FLAG_SHOW_UI
                )
                CommandResult(true, "సౌండ్ ఆన్ చేశాను", "Unmuted audio")
            }

            VoiceCommand.MediaPlayPause -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                CommandResult(true, "మీడియా ప్లే/పాజ్ చేశాను", "Toggled play/pause")
            }

            VoiceCommand.MediaNext -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                CommandResult(true, "తరువాతి పాట పెట్టాను", "Next track")
            }

            VoiceCommand.MediaPrevious -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                CommandResult(true, "ముందు పాట పెట్టాను", "Previous track")
            }

            is VoiceCommand.SetFlashlight -> setFlashlight(command.enabled)

            is VoiceCommand.OpenSettings -> openSettings(command.section)

            is VoiceCommand.OpenApp -> openApp(command.appName)

            is VoiceCommand.CallContact -> callTarget(command.target)

            is VoiceCommand.WebSearch -> openWebSearch(command.query)

            is VoiceCommand.SetAlarm -> setAlarm(command.hour, command.minute)

            is VoiceCommand.Unknown -> CommandResult(
                false,
                "అర్థం కాలేదు: \"${command.rawText}\"",
                "Did not understand: \"${command.rawText}\""
            )
        }
    }

    private fun requireAccessibility(action: (VoiceAccessibilityService) -> Boolean): Boolean? {
        val service = VoiceAccessibilityService.instance ?: return null
        return action(service)
    }

    private fun Boolean?.toResult(okTe: String, okEn: String): CommandResult {
        return when (this) {
            null -> accessibilityMissingResult()
            true -> CommandResult(true, okTe, okEn)
            false -> CommandResult(false, "ఆ చర్య సాధ్యపడలేదు", "Action could not be performed")
        }
    }

    private fun accessibilityMissingResult(): CommandResult {
        return if (VoiceAccessibilityService.isEnabledInSettings(context)) {
            CommandResult(
                false,
                "Accessibility రీ-స్టార్ట్ చేయాలి: Settings → Accessibility → SwaraControl OFF చేసి మళ్లీ ON చేయండి",
                "Accessibility disconnected: toggle SwaraControl OFF and back ON in Settings"
            )
        } else {
            CommandResult(
                false,
                "ముందుగా Accessibility Service ఆన్ చేయండి",
                "Please enable SwaraControl Accessibility Service first"
            )
        }
    }

    private fun sendMediaKey(keyCode: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun setFlashlight(enabled: Boolean): CommandResult {
        return try {
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return CommandResult(false, "ఫ్లాష్‌లైట్ అందుబాటులో లేదు", "Flashlight not available")

            cameraManager.setTorchMode(cameraId, enabled)
            if (enabled) {
                CommandResult(true, "ఫ్లాష్‌లైట్ ఆన్ చేశాను", "Flashlight turned on")
            } else {
                CommandResult(true, "ఫ్లాష్‌లైట్ ఆఫ్ చేశాను", "Flashlight turned off")
            }
        } catch (e: Exception) {
            CommandResult(false, "ఫ్లాష్‌లైట్ మార్చలేకపోయాను", "Failed to toggle flashlight")
        }
    }

    private fun openSettings(section: String?): CommandResult {
        val action = when (section) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            CommandResult(true, "సెట్టింగ్స్ ఓపెన్ చేశాను", "Opened settings")
        } catch (_: Exception) {
            CommandResult(false, "సెట్టింగ్స్ ఓపెన్ చేయలేకపోయాను", "Could not open settings")
        }
    }

    private data class ResolvedApp(val packageName: String, val label: String)

    private fun openApp(rawName: String): CommandResult {
        val resolved = findInstalledApp(rawName)
        if (resolved != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(resolved.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return CommandResult(true, "${resolved.label} ఓపెన్ చేశాను", "Opened ${resolved.label}")
            }
        }

        // Fallback: maybe user said "<button> ఓపెన్ చేయి" intending to tap a button on screen
        val accessibility = VoiceAccessibilityService.instance
        if (accessibility != null && accessibility.clickByText(rawName)) {
            return CommandResult(true, "\"$rawName\" ఓపెన్ చేశాను", "Tapped \"$rawName\"")
        }

        return CommandResult(
            false,
            "\"$rawName\" యాప్ ఫోన్‌లో దొరకలేదు",
            "App \"$rawName\" not found"
        )
    }

    private fun findInstalledApp(rawName: String): ResolvedApp? {
        val normalized = AppAliases.resolve(rawName)
        val compact = normalized.replace(" ", "")
        if (compact.length < 2) return null
        val pm = context.packageManager

        // 1. Direct package-name match for popular apps
        AppAliases.knownPackages[normalized]?.let { pkg ->
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                val appLabel = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) {
                    normalized.replaceFirstChar { it.uppercase() }
                }
                return ResolvedApp(pkg, appLabel)
            }
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(launcherIntent, 0)

        // 2. Exact label match
        apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            label == normalized || label.replace(" ", "") == compact
        }?.let { return ResolvedApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }

        // 3. Substring label or package match
        apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label.contains(normalized) || label.replace(" ", "").contains(compact) || pkg.contains(compact)
        }?.let { return ResolvedApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }

        // 4. Gentle fuzzy edit-distance match for minor speech-to-text typos
        if (compact.length >= 4) {
            val maxDist = if (compact.length >= 7) 2 else 1
            var bestApp: ResolvedApp? = null
            var bestDist = Int.MAX_VALUE
            for (info in apps) {
                val label = info.loadLabel(pm).toString()
                val labelCompact = label.lowercase().replace(" ", "")
                if (labelCompact.length < 3) continue
                val dist = AppAliases.editDistance(compact, labelCompact)
                if (dist <= maxDist && dist < bestDist) {
                    bestDist = dist
                    bestApp = ResolvedApp(info.activityInfo.packageName, label)
                }
            }
            if (bestApp != null) return bestApp
        }

        return null
    }

    private fun callTarget(target: String): CommandResult {
        val cleaned = target.trim()
        val digitsOnly = cleaned.filter { it.isDigit() || it == '+' }

        val phoneNumber = if (digitsOnly.length >= 6 && digitsOnly.count { it.isDigit() } >= cleaned.replace(" ", "").length - 1) {
            digitsOnly
        } else {
            lookupContactNumber(cleaned)
                ?: return CommandResult(
                    false,
                    "\"$cleaned\" కాంటాక్ట్ దొరకలేదు (Contacts అనుమతి చెక్ చేయండి)",
                    "Contact \"$cleaned\" not found (check Contacts permission)"
                )
        }

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = if (hasCallPermission) {
            Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber"))
        } else {
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber"))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)

        return if (hasCallPermission) {
            CommandResult(true, "$cleaned కు కాల్ చేస్తున్నాను", "Calling $cleaned")
        } else {
            CommandResult(true, "$cleaned నంబర్ డయలర్‌లో పెట్టాను", "Opened dialer for $cleaned")
        }
    }

    private fun lookupContactNumber(nameQuery: String): String? {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return null

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$nameQuery%")

        return try {
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(1)
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun openWebSearch(query: String): CommandResult {
        val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return CommandResult(true, "\"$query\" కోసం వెతుకుతున్నాను", "Searching for \"$query\"")
    }

    private fun setAlarm(hour: Int, minute: Int): CommandResult {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val formatted = String.format("%02d:%02d", hour, minute)
            CommandResult(true, "$formatted కు అలారం సెట్ చేస్తున్నాను", "Setting alarm for $formatted")
        } catch (_: Exception) {
            CommandResult(false, "అలారం యాప్ ఓపెన్ చేయలేకపోయాను", "Could not open alarm app")
        }
    }
}
