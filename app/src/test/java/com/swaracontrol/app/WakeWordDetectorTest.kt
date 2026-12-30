package com.swaracontrol.app

import com.swaracontrol.app.voice.WakeWordDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordDetectorTest {

    @Test
    fun detectsStandaloneTeluguWakePhrases() {
        val match1 = WakeWordDetector.detect("హే స్వర")
        assertNotNull(match1)
        assertFalse(match1!!.hasInlineCommand)

        val match2 = WakeWordDetector.detect("హే స్వరా")
        assertNotNull(match2)
        assertFalse(match2!!.hasInlineCommand)

        val match3 = WakeWordDetector.detect("హేస్వర")
        assertNotNull(match3)
        assertFalse(match3!!.hasInlineCommand)

        val match4 = WakeWordDetector.detect("స్వరా")
        assertNotNull(match4)
        assertFalse(match4!!.hasInlineCommand)
    }

    @Test
    fun detectsInlineCommandInSingleSentence() {
        val matchTe = WakeWordDetector.detect("హే స్వర యూట్యూబ్ ఆన్ చెయ్యి")
        assertNotNull(matchTe)
        assertTrue(matchTe!!.hasInlineCommand)
        assertEquals("యూట్యూబ్ ఆన్ చెయ్యి", matchTe.remainingCommand)

        val matchEn = WakeWordDetector.detect("Hey Swara, open Instagram.")
        assertNotNull(matchEn)
        assertTrue(matchEn!!.hasInlineCommand)
        assertEquals("open Instagram", matchEn.remainingCommand)

        val matchSingle = WakeWordDetector.detect("స్వర ఫ్లాష్ ఆన్")
        assertNotNull(matchSingle)
        assertEquals("ఫ్లాష్ ఆన్", matchSingle!!.remainingCommand)
    }

    @Test
    fun detectsWakeWordEvenWithLeadingNoiseWords() {
        val match = WakeWordDetector.detect("అరే హే స్వర కిందికి")
        assertNotNull(match)
        assertEquals("కిందికి", match!!.remainingCommand)
    }

    @Test
    fun ignoresUnrelatedSpeech() {
        assertNull(WakeWordDetector.detect("యూట్యూబ్ ఓపెన్ చెయ్యి"))
        assertNull(WakeWordDetector.detect("నాకు ఫోన్ కాల్ వచ్చింది"))
        assertNull(WakeWordDetector.detect("ఈరోజు వాతావరణం బాగుంది"))
    }
}
