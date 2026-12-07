package com.example.aichat.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test

class PrewarmIndicesTest {

    @Test
    fun messagesAroundTheScreenAreListedNearestFirst() {
        assertEquals(listOf(4, 8, 3, 9, 2, 10), prewarmIndices(visible = 5..7, settledCount = 20))
    }

    @Test
    fun onlyMessagesBeforeTheFirstOneExistAtTheTop() {
        assertEquals(listOf(2, 3, 4), prewarmIndices(visible = 0..1, settledCount = 10))
    }

    @Test
    fun messagesNotYetSettledAreNotListed() {
        assertEquals(listOf(1), prewarmIndices(visible = 0..0, settledCount = 2))
    }

    @Test
    fun nothingIsListedWhenEveryMessageIsOnScreen() {
        assertEquals(emptyList<Int>(), prewarmIndices(visible = 0..9, settledCount = 10))
    }

    @Test
    fun nothingIsListedWhenNoItemIsVisible() {
        assertEquals(emptyList<Int>(), prewarmIndices(visible = IntRange.EMPTY, settledCount = 10))
    }
}
