package com.jarvis.ai

import com.jarvis.ai.memory.SecretFilter
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SecretFilterTest {

    @Test
    fun passwordsAreRefusedForNotes() {
        assertNotNull(SecretFilter.check("my password is hunter2"))
    }

    @Test
    fun ordinaryNoteIsAccepted() {
        assertNull(SecretFilter.check("my exam is on monday"))
    }

    @Test
    fun googleApiKeyIsRefusedEvenInTranscript() {
        assertNotNull(SecretFilter.check("AIzaSyA1234567890abcdefghijklmnop", strict = false))
    }

    @Test
    fun wordsOnlyBlockedForNotes() {
        assertNotNull(SecretFilter.check("token of thought"))
        assertNull(SecretFilter.check("token of thought", strict = false))
    }
}
