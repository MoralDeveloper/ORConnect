package com.example.aichat.ui.main

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SentImagesTest {

    @Test
    fun aWidePictureFillsTheWidthLimitAndKeepsItsProportions() {
        val size = fittedSize(pixelWidth = 4000, pixelHeight = 1000, maxWidth = 300.dp, maxHeight = 600.dp)

        assertEquals(300.dp to 75.dp, size)
    }

    @Test
    fun aTallPictureFillsTheHeightLimitAndIsNarrowed() {
        val size = fittedSize(pixelWidth = 100, pixelHeight = 400, maxWidth = 300.dp, maxHeight = 600.dp)

        assertEquals(150.dp to 600.dp, size)
    }

    @Test
    fun aPictureWithTheLimitsProportionsFillsBothLimits() {
        val size = fittedSize(pixelWidth = 1, pixelHeight = 2, maxWidth = 300.dp, maxHeight = 600.dp)

        assertEquals(300.dp to 600.dp, size)
    }

    @Test
    fun aPictureSmallerThanTheLimitsIsScaledUpToTheWidthLimit() {
        val size = fittedSize(pixelWidth = 96, pixelHeight = 96, maxWidth = 300.dp, maxHeight = 600.dp)

        assertEquals(300.dp to 300.dp, size)
    }
}
