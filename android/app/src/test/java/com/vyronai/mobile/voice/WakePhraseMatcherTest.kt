package com.vyronai.mobile.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakePhraseMatcherTest {
    @Test fun acceptsCommonOfflineRecognizerTranscriptions() {
        assertTrue(WakePhraseMatcher.matches("hey b one"))
        assertTrue(WakePhraseMatcher.matches("Hey B-One"))
        assertTrue(WakePhraseMatcher.matches("hey bee one"))
        assertTrue(WakePhraseMatcher.matches("hey be one"))
        assertTrue(WakePhraseMatcher.matches("please hey B one"))
    }

    @Test fun rejectsUnrelatedSpeech() {
        assertFalse(WakePhraseMatcher.matches("hey vyron"))
        assertFalse(WakePhraseMatcher.matches("hello everyone"))
        assertFalse(WakePhraseMatcher.matches("B one"))
    }
}
