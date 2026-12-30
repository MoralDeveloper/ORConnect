package com.example.aichat.ui.reply

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.pie.data.PieChartModelProducer
import kotlinx.coroutines.runBlocking
import kotlin.math.sqrt

private const val MarkdownAndCode = "# Result\n\nUse **bold**, *italic* and `inline code`.\n\n" +
    "- first item\n- second item\n\n```kotlin\nval total = items.sum()\n```"

// The "$" signs inside the fence are code, so only the formula in the first block is math.
private const val MathAndCode = "Euler's identity is \$e^{i\\pi} + 1 = 0\$.\n\n" +
    "```sh\necho \"\$HOME\" costs \$5\n```\n\nThat is all."

private const val TablesAndAlerts = "| Module | Purpose and compatibility details |\n|---|---|\n" +
    "| `-m2` | Material 2 defaults with the original component styling |\n" +
    "| `-m3` | Material 3 defaults with enough detail to wrap onto multiple lines |\n\n" +
    "> [!NOTE]\n> GitHub alerts render with an accent bar, an icon and a title.\n\n" +
    "> [!WARNING]\n> Every color and dimension is configurable."

private const val CheckboxesAndInlineCode = "- [x] Checked checkbox\n- [ ] Unchecked checkbox\n\n" +
    "Inline `code spans` get a rounded background."

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 360)
@Composable
fun AssistantReplyMarkdownAndCode() {
    AIChatTheme { ReplyPreview(MarkdownAndCode) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 360)
@Composable
fun AssistantReplyMathAndCode() {
    AIChatTheme { ReplyPreview(MathAndCode) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
fun AssistantReplyTablesAndAlerts() {
    AIChatTheme { ReplyPreview(TablesAndAlerts) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 240)
@Composable
fun AssistantReplyCheckboxesAndInlineCode() {
    AIChatTheme { ReplyPreview(CheckboxesAndInlineCode) }
}

// A tag on its own line, which the Markdown renderer used to drop, so the reply showed nothing.
private const val LoneHtmlTag = "<div>"

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 120)
@Composable
fun AssistantReplyLoneHtmlTag() {
    AIChatTheme { ReplyPreview(LoneHtmlTag) }
}

private const val HtmlTagsInReply = "Wrap it in <div>...</div> and mark <b>bold</b> text.\n\n" +
    "<div>\nA block of HTML.\n</div>\n\n" +
    "<details>\n<summary>More</summary>\nHidden text.\n</details>\n\n" +
    "Code keeps its tags: `<div>` and\n\n```html\n<div>Kept</div>\n```"

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
fun AssistantReplyHtmlTags() {
    AIChatTheme { ReplyPreview(HtmlTagsInReply) }
}

// The model is filled before the first frame, so the screenshot does not depend on Vico's asynchronous transaction.
private val ColumnChart = ChartSpec(
    type = ChartType.COLUMN,
    title = "Sales",
    labels = listOf("Jan", "Feb", "Mar", "Apr"),
    series = listOf(ChartSeries(values = listOf(4f, 7f, 5f, 9f))),
)

private val LineChart = ChartSpec(
    type = ChartType.LINE,
    labels = listOf("Jan", "Feb", "Mar", "Apr"),
    series = listOf(ChartSeries(values = listOf(3f, 2f, 6f, 5f))),
)

private val GroupedColumns = ChartSpec(
    type = ChartType.COLUMN,
    title = "Sales by year",
    labels = listOf("Jan", "Feb", "Mar", "Apr"),
    series = listOf(
        ChartSeries(name = "2025", values = listOf(4f, 7f, 5f, 9f)),
        ChartSeries(name = "2026", values = listOf(6f, 5f, 8f, 7f)),
    ),
)

private val TwoLines = ChartSpec(
    type = ChartType.LINE,
    title = "Temperature (°C)",
    labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri"),
    series = listOf(
        ChartSeries(name = "High", values = listOf(22f, 24f, 21f, 26f, 25f)),
        ChartSeries(name = "Low", values = listOf(14f, 15f, 13f, 17f, 16f)),
    ),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 300)
@Composable
fun AssistantReplyColumnChart() {
    AIChatTheme { ChartPreview(ColumnChart) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 300)
@Composable
fun AssistantReplyLineChart() {
    AIChatTheme { ChartPreview(LineChart) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 340)
@Composable
fun AssistantReplyGroupedColumnChart() {
    AIChatTheme { ChartPreview(GroupedColumns) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 340)
@Composable
fun AssistantReplyTwoLineChart() {
    AIChatTheme { ChartPreview(TwoLines) }
}

// A chart the model sized: a fraction of the screen, narrower than the reply and taller than its default height.
private val SizedColumnChart = ColumnChart.copy(width = 0.6, height = 0.5)

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 380)
@Composable
fun AssistantReplySizedColumnChart() {
    AIChatTheme { ChartPreview(SizedColumnChart) }
}

// Both halves of the circle are values at the same x, so the chart draws the upper and the lower curve of one series.
private val CircleOutline = ChartSpec(
    type = ChartType.LINE,
    series = listOf(
        (-8..8).map { it / 4.0 }.let { xs ->
            val halfHeights = xs.map { x -> sqrt(4.0 - x * x) }
            ChartSeries(
                name = "Circle",
                x = xs.flatMap { listOf(it, it) },
                values = halfHeights.flatMap { listOf(-it.toFloat(), it.toFloat()) },
            )
        },
    ),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 420)
@Composable
fun AssistantReplyCircleChart() {
    AIChatTheme { ChartPreview(CircleOutline) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 400)
@Composable
fun AssistantReplyPieChart() {
    AIChatTheme { PiePreview(ThreeSlicePie) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 440)
@Composable
fun AssistantReplyPieChartFourSlices() {
    AIChatTheme { PiePreview(FourSlicePie) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 500)
@Composable
fun AssistantReplyPieChartSixSlices() {
    AIChatTheme { PiePreview(SixSlicePie) }
}

@Composable
private fun ChartPreview(spec: ChartSpec) {
    Surface(color = MaterialTheme.colorScheme.background) {
        DrawChart(
            spec = spec,
            modelProducer = remember(spec) { filledModel(spec) },
            modifier = Modifier.padding(16.dp),
        )
    }
}

private fun filledModel(spec: ChartSpec): CartesianChartModelProducer =
    CartesianChartModelProducer().also { producer -> runBlocking { producer.setChart(spec) } }

private val ThreeSlicePie = ChartSpec(
    type = ChartType.PIE,
    title = "Time per day",
    labels = listOf("Work", "Sleep", "Free time"),
    series = listOf(ChartSeries(values = listOf(9f, 8f, 7f))),
)

private val FourSlicePie = ChartSpec(
    type = ChartType.PIE,
    title = "Monthly budget",
    labels = listOf("Rent", "Food", "Transport", "Savings"),
    series = listOf(ChartSeries(values = listOf(1200f, 450f, 150f, 300f))),
)

private val SixSlicePie = ChartSpec(
    type = ChartType.PIE,
    title = "Monthly budget by category",
    labels = listOf("Rent", "Food", "Transport", "Savings", "Utilities", "Leisure"),
    series = listOf(ChartSeries(values = listOf(1200f, 450f, 150f, 300f, 200f, 250f))),
)

// A pie chart the model sized: a fraction of the screen, narrower and shorter than its default.
private val SizedPie = ThreeSlicePie.copy(width = 0.5, height = 0.4)

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 420)
@Composable
fun AssistantReplySizedPieChart() {
    AIChatTheme { PiePreview(SizedPie) }
}

@Composable
private fun PiePreview(spec: ChartSpec) {
    Surface(color = MaterialTheme.colorScheme.background) {
        DrawPieChart(
            spec = spec,
            modelProducer = remember(spec) { filledPieModel(spec) },
            modifier = Modifier.padding(16.dp),
        )
    }
}

private fun filledPieModel(spec: ChartSpec): PieChartModelProducer =
    PieChartModelProducer().also { producer -> runBlocking { producer.setPie(spec) } }

private const val QuadraticCalculation = "Solve \$x^2 - 5x + 6 = 0\$ with the quadratic formula:\n\n" +
    "\$\$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\$\$\n\n" +
    "The roots are \$x = 2\$ and \$x = 3\$, where the graph crosses zero."

private val QuadraticGraph = ChartSpec(
    type = ChartType.LINE,
    title = "y = x² - 5x + 6",
    labels = listOf("0", "1", "2", "3", "4", "5"),
    series = listOf(ChartSeries(values = listOf(6f, 2f, 0f, 0f, 2f, 6f))),
)

private const val SquareAreas = "The area of a square with side \$s\$ is \$A = s^2\$. For sides 1 to 4:"

private val SquareAreaColumns = ChartSpec(
    type = ChartType.COLUMN,
    title = "Area (A = s²)",
    labels = listOf("1", "2", "3", "4"),
    series = listOf(ChartSeries(values = listOf(1f, 4f, 9f, 16f))),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
fun AssistantReplyQuadraticGraph() {
    AIChatTheme { ReplyWithChartPreview(QuadraticCalculation, QuadraticGraph) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 460)
@Composable
fun AssistantReplySquareAreaColumns() {
    AIChatTheme { ReplyWithChartPreview(SquareAreas, SquareAreaColumns) }
}

@Composable
private fun ReplyWithChartPreview(text: String, spec: ChartSpec) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            AssistantReply(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            DrawChart(
                spec = spec,
                modelProducer = remember(spec) { filledModel(spec) },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun ReplyPreview(text: String) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            AssistantReply(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
