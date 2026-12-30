package com.swaracontrol.app

import com.swaracontrol.app.voice.VoiceCommand
import com.swaracontrol.app.voice.VoiceCommandParser
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun parsesTeluguNavigationCommands() {
        assertEquals(VoiceCommand.Back, VoiceCommandParser.parse("వెనక్కి"))
        assertEquals(VoiceCommand.Home, VoiceCommandParser.parse("హోమ్"))
        assertEquals(VoiceCommand.Recents, VoiceCommandParser.parse("రీసెంట్స్"))
        assertEquals(VoiceCommand.Notifications, VoiceCommandParser.parse("నోటిఫికేషన్లు"))
        assertEquals(VoiceCommand.LockScreen, VoiceCommandParser.parse("స్క్రీన్ లాక్"))
        assertEquals(VoiceCommand.Screenshot, VoiceCommandParser.parse("స్క్రీన్ షాట్"))
    }

    @Test
    fun parsesEnglishAndTanglishScrollCommands() {
        assertEquals(VoiceCommand.ScrollDown, VoiceCommandParser.parse("కిందికి"))
        assertEquals(VoiceCommand.ScrollDown, VoiceCommandParser.parse("kindiki"))
        assertEquals(VoiceCommand.ScrollUp, VoiceCommandParser.parse("scroll up"))
        assertEquals(VoiceCommand.SwipeLeft, VoiceCommandParser.parse("ఎడమవైపు"))
        assertEquals(VoiceCommand.SwipeRight, VoiceCommandParser.parse("swipe right"))
    }

    @Test
    fun parsesOpenAppCommands() {
        assertEquals(VoiceCommand.OpenApp("వాట్సాప్"), VoiceCommandParser.parse("వాట్సాప్ ఓపెన్ చేయి"))
        assertEquals(VoiceCommand.OpenApp("ఇంస్టాగ్రామ్"), VoiceCommandParser.parse("ఇంస్టాగ్రామ్ ఓపెన్ చెయ్యి"))
        assertEquals(VoiceCommand.OpenApp("యూట్యూబ్"), VoiceCommandParser.parse("యూట్యూబ్ ఆన్ చెయ్యి"))
        assertEquals(VoiceCommand.OpenApp("యూట్యూబ్"), VoiceCommandParser.parse("యూట్యూబ్ ఆన్ చేయి"))
        assertEquals(VoiceCommand.OpenApp("వాట్సాప్"), VoiceCommandParser.parse("వాట్సాప్ ఆన్ చేయండి"))
        assertEquals(VoiceCommand.OpenApp("ఇంస్టాగ్రామ్"), VoiceCommandParser.parse("ఇంస్టాగ్రామ్ యాప్ ఓపెన్ చెయ్యి."))
        assertEquals(VoiceCommand.OpenApp("ఫోన్‌పే".replace("\u200C", "")), VoiceCommandParser.parse("ఫోన్‌పే పెట్టు"))
        assertEquals(VoiceCommand.OpenApp("YouTube"), VoiceCommandParser.parse("open YouTube"))
        assertEquals(VoiceCommand.OpenApp("కెమెరా"), VoiceCommandParser.parse("కెమెరా తెరువు"))
    }

    @Test
    fun parsesClickAndTypeCommands() {
        assertEquals(VoiceCommand.ClickText("Send"), VoiceCommandParser.parse("Send నొక్కు"))
        assertEquals(VoiceCommand.ClickText("Search"), VoiceCommandParser.parse("click Search"))
        assertEquals(VoiceCommand.TypeText("నమస్కారం"), VoiceCommandParser.parse("టైప్ చేయి నమస్కారం"))
        assertEquals(VoiceCommand.TypeText("hello world"), VoiceCommandParser.parse("type hello world"))
    }

    @Test
    fun parsesFlashlightVolumeAndMedia() {
        assertEquals(VoiceCommand.SetFlashlight(true), VoiceCommandParser.parse("ఫ్లాష్ ఆన్"))
        assertEquals(VoiceCommand.SetFlashlight(false), VoiceCommandParser.parse("flashlight off"))
        assertEquals(VoiceCommand.VolumeUp, VoiceCommandParser.parse("వాల్యూమ్ పెంచు"))
        assertEquals(VoiceCommand.VolumeDown, VoiceCommandParser.parse("volume down"))
        assertEquals(VoiceCommand.Mute, VoiceCommandParser.parse("మ్యూట్"))
        assertEquals(VoiceCommand.Unmute, VoiceCommandParser.parse("unmute"))
        assertEquals(VoiceCommand.MediaNext, VoiceCommandParser.parse("తరువాతి పాట"))
    }

    @Test
    fun parsesCallsSearchAndAlarms() {
        assertEquals(VoiceCommand.CallContact("అమ్మా"), VoiceCommandParser.parse("కాల్ అమ్మా"))
        assertEquals(VoiceCommand.CallContact("రవి"), VoiceCommandParser.parse("రవి కి కాల్ చేయి"))
        assertEquals(VoiceCommand.CallContact("9876543210"), VoiceCommandParser.parse("call 9876543210"))
        assertEquals(VoiceCommand.WebSearch("హైదరాబాద్ వాతావరణం"), VoiceCommandParser.parse("సెర్చ్ హైదరాబాద్ వాతావరణం"))
        assertEquals(VoiceCommand.SetAlarm(6, 30), VoiceCommandParser.parse("అలారం 6 30"))
        assertEquals(VoiceCommand.SetAlarm(7, 15), VoiceCommandParser.parse("alarm 7:15"))
    }
}
