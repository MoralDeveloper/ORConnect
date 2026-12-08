package com.example.aichat.ui.main

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SentImagesTest {

    @Test
    fun aWidePictureFillsTheBubbleWidthAndKeepsItsProportions() {
        val size = fittedSize(pixelWidth = 4000, pixelHeight = 1000, maxWidth = 480.dp, maxHeight = 240.dp)

        assertEquals(480.dp to 120.dp, size)
    }

    @Test
    fun aTallPictureFillsTheMaximumHeightAndIsNarrowed() {
        val size = fittedSize(pixelWidth = 100, pixelHeight = 400, maxWidth = 480.dp, maxHeight = 240.dp)

        assertEquals(60.dp to 240.dp, size)
    }

    @Test
    fun aPictureSmallerThanTheLimitsIsScaledUpToTheMaximumHeight() {
        val size = fittedSize(pixelWidth = 96, pixelHeight = 96, maxWidth = 480.dp, maxHeight = 240.dp)

        assertEquals(240.dp to 240.dp, size)
    }
}
