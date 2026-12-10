package com.example.aichat.data.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportedFileTypesTest {

    @Test
    fun theFilesPickerOffersEachKindOfFileOpenRouterReads() {
        assertTrue("image/png" in SupportedFileMimeTypes)
        assertTrue("video/mp4" in SupportedFileMimeTypes)
        assertTrue("audio/wav" in SupportedFileMimeTypes)
        assertTrue("application/pdf" in SupportedFileMimeTypes)
        assertTrue("text/plain" in SupportedFileMimeTypes)
    }

    @Test
    fun eachTypeIsListedOnlyOnce() {
        assertEquals(SupportedFileMimeTypes.size, SupportedFileMimeTypes.distinct().size)
    }

    @Test
    fun theListHoldsNoWildcards() {
        assertTrue(SupportedFileMimeTypes.none { it.contains('*') })
    }
}
