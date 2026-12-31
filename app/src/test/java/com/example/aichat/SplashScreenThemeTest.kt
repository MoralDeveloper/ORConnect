package com.example.aichat

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.VectorDrawable
import androidx.test.core.app.ApplicationProvider
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class SplashScreenThemeTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun startingThemeUsesDedicatedIconAndReturnsToAppTheme() {
        val theme = context.resources.newTheme()
        theme.applyStyle(R.style.Theme_AIChat_Starting, true)
        val attributes = intArrayOf(
            androidx.core.splashscreen.R.attr.windowSplashScreenBackground,
            androidx.core.splashscreen.R.attr.windowSplashScreenAnimatedIcon,
            androidx.core.splashscreen.R.attr.postSplashScreenTheme,
        )
        val values = theme.obtainStyledAttributes(attributes)
        try {
            assertEquals(Color.WHITE, values.getColor(0, Color.TRANSPARENT))
            assertEquals(R.drawable.ic_splash_screen, values.getResourceId(1, 0))
            assertEquals(R.style.Theme_AIChat, values.getResourceId(2, 0))
        } finally {
            values.recycle()
        }
    }

    @Test
    fun splashIconIsA288DpVector() {
        val drawable = requireNotNull(context.getDrawable(R.drawable.ic_splash_screen))

        assertTrue(drawable is VectorDrawable)
        val density = context.resources.displayMetrics.density
        assertEquals(288f, drawable.intrinsicWidth / density, 0.01f)
        assertEquals(288f, drawable.intrinsicHeight / density, 0.01f)
    }

    @Test
    fun splashArtworkFitsInsideCentralSafeCircle() {
        val parser = context.resources.getXml(R.drawable.ic_splash_screen)
        val pathData = buildString {
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "path") {
                    append(
                        parser.getAttributeValue(
                            "http://schemas.android.com/apk/res/android",
                            "pathData",
                        ),
                    )
                    append(' ')
                }
            }
        }
        val coordinates = Regex("[-+]?(?:\\d*\\.\\d+|\\d+\\.?)")
            .findAll(pathData)
            .map { it.value.toFloat() }
            .toList()

        assertTrue(coordinates.isNotEmpty())
        assertEquals(0, coordinates.size % 2)
        val maximumRadius = coordinates.chunked(2).maxOf { point ->
            val x = point[0] - 144f
            val y = point[1] - 144f
            sqrt(x * x + y * y)
        }
        assertTrue("Maximum control-point radius was $maximumRadius", maximumRadius <= 96f)
    }
}
