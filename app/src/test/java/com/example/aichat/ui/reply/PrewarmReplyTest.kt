package com.example.aichat.ui.reply

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.aichat.ui.math.FormulaKey
import com.example.aichat.ui.math.FormulaResult
import com.example.aichat.ui.math.formulaKeysOf
import com.example.aichat.ui.math.parseMathSegments
import com.example.aichat.ui.math.rememberFormulas
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PrewarmReplyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val black = 0xFF000000.toInt()

    @Test
    fun aPrewarmedFormulaIsReadyOnTheFirstComposition() {
        // The formula is unique to this test, so nothing else has cached it.
        val text = "Ratio: \$\\frac{prewarm}{first}\$"
        val keys = formulaKeysOf(parseMathSegments(text), black)
        runBlocking { prewarmReply(text, context, black) }

        var results: Map<FormulaKey, FormulaResult> = emptyMap()
        composeTestRule.setContent { results = rememberFormulas(keys) }

        assertTrue(results.getValue(keys.single()) is FormulaResult.Ready)
    }
}
