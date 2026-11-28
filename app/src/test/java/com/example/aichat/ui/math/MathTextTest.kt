package com.example.aichat.ui.math

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MathTextTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aFormulaRaTeXCannotDrawShowsItsSourceInTheLine() {
        val text = "Use \$\\notARealCommand\$ here"
        setMathText(text)

        composeTestRule.waitUntil { composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun aDisplayFormulaRaTeXCannotDrawShowsItsSourceInItsOwnBlock() {
        val source = "\$\$\\notARealCommand\$\$"
        setMathText("The result is\n$source")

        composeTestRule.waitUntil { composeTestRule.onAllNodesWithText(source).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText(source).assertIsDisplayed()
        composeTestRule.onNodeWithText("The result is").assertIsDisplayed()
    }

    @Test
    fun aDisplayFormulaIsDescribedByItsLatex() {
        setMathText("The result is\n\$\$\\frac{1}{2}\$\$")

        composeTestRule.waitUntil {
            composeTestRule.onAllNodesWithContentDescription("\\frac{1}{2}").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("The result is").assertIsDisplayed()
    }

    @Test
    fun anInlineFormulaIsReadWithoutItsDelimiters() {
        setMathText("Use \$x^2\$ here")

        composeTestRule.waitUntil {
            composeTestRule.onAllNodesWithText("Use x^2 here").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Use x^2 here").assertIsDisplayed()
    }

    @Test
    fun anUnclosedDelimiterWhileStreamingStaysLiteral() {
        setMathText("The area is \$\\pi r")

        composeTestRule.onNodeWithText("The area is \$\\pi r").assertIsDisplayed()
    }

    @Test
    fun textWithoutMathIsShownAsItIs() {
        setMathText("No formulas, just a sentence.")

        composeTestRule.onNodeWithText("No formulas, just a sentence.").assertIsDisplayed()
    }

    private fun setMathText(text: String) {
        composeTestRule.setContent {
            AIChatTheme {
                MathText(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.Black,
                )
            }
        }
    }
}
