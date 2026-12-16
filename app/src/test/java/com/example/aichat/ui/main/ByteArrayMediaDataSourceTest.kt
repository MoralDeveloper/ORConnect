package com.example.aichat.ui.main

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ByteArrayMediaDataSourceTest {
    private val bytes = byteArrayOf(10, 11, 12, 13, 14)
    private val source = ByteArrayMediaDataSource(bytes)

    @Test
    fun itReportsTheSizeOfTheVideo() {
        assertEquals(5L, source.size)
    }

    @Test
    fun itReadsFromThePositionRequested() {
        val buffer = ByteArray(3)

        val count = source.readAt(1, buffer, 0, 3)

        assertEquals(3, count)
        assertArrayEquals(byteArrayOf(11, 12, 13), buffer)
    }

    @Test
    fun itReturnsTheBytesLeftWhenTheReadRunsPastTheEnd() {
        val buffer = ByteArray(4)

        val count = source.readAt(3, buffer, 1, 4)

        assertEquals(2, count)
        assertArrayEquals(byteArrayOf(0, 13, 14, 0), buffer)
    }

    @Test
    fun itReportsTheEndOfTheVideoAtTheLastPosition() {
        assertEquals(-1, source.readAt(5, ByteArray(2), 0, 2))
    }
}
