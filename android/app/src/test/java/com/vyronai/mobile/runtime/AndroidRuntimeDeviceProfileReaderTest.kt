package com.vyronai.mobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidRuntimeDeviceProfileReaderTest {
    @Test
    fun selectsFirstAbiInAndroidSupportedOrder() {
        assertEquals(
            "arm64-v8a",
            AndroidRuntimeDeviceProfileReader.primaryAbi(listOf("arm64-v8a", "armeabi-v7a"))
        )
    }

    @Test
    fun returnsEmptyAbiWhenPlatformReportsNoSupportedAbi() {
        assertEquals("", AndroidRuntimeDeviceProfileReader.primaryAbi(emptyList()))
    }
}
