package com.example.aichat.data.chat

import com.example.aichat.data.graph.PlotFunction
import com.example.aichat.data.graph.plotFunctions
import com.example.aichat.ui.reply.ChartSpec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** The most rounds of tool calls in one reply. After them the model is offered no tools and must answer in text. */
internal const val MaxToolRounds = 3

private const val PlotFunctionsName = "plot_functions"

/** A function tool offered to the model, in the form that the Responses API reads from the `tools` of a request. */
@Serializable
internal class ToolDefinition(
    val type: String,
    val name: String,
    val description: String,
    val parameters: JsonElement,
)

/**
 * What a tool call produced: the text the model reads back, the chart the user sees when the call drew one, and the
 * chat title the call gave.
 */
internal class ToolResult(val content: String, val chart: ChartSpec? = null, val title: String? = null)

/** The system prompt sentence that describes the tools. It is added only for models that can call them. */
internal val ToolSystemPrompt: String = """
    - When the plot_functions tool is available, use it to draw a graph of functions of x, instead of writing a line chart of points yourself. The app computes every point exactly, so the graph is accurate. Draw all the functions of one graph in one call, with at most 3 functions. For a circle of radius 2, draw y = sqrt(4 - x^2) and y = -sqrt(4 - x^2) over the same x range, such as -2.5 to 2.5. Write a negated power as -(x^2). After the tool returns, give a short answer in text, and do not list the points.
    """.trimIndent()

internal val PlotFunctionsTool = ToolDefinition(
    type = "function",
    name = PlotFunctionsName,
    description = "Draws the graph of one to three functions y = f(x) for the user on a numeric x-axis. The app computes " +
        "every point exactly, so use this instead of writing the points yourself. In an expression, x is the only " +
        "variable. Write operators explicitly, such as 2*x, and write a negated power as -(x^2), because -x^2 is read as " +
        "(-x)^2. Available: + - * / ^, the constants pi and e, and the functions sin, cos, tan, asin, acos, atan, sqrt, " +
        "abs, exp, ln (natural logarithm) and log (base 10). Points where a function is undefined are left out.",
    parameters = Json.parseToJsonElement(PlotFunctionsParameters),
)

/** Runs one call from the model. A call that fails returns the error as its content, so that the model can correct it. */
internal fun runToolCall(call: ToolCall): ToolResult = when (call.function.name) {
    PlotFunctionsName -> runPlotFunctions(call.function.arguments)
    SetChatTitleName -> runSetChatTitle(call.function.arguments)
    else -> ToolResult(
        "Error: unknown tool \"${call.function.name}\". Only $PlotFunctionsName and $SetChatTitleName are available.",
    )
}

private fun runPlotFunctions(arguments: String): ToolResult {
    val request = runCatching { ArgumentsJson.decodeFromString<PlotFunctionsArguments>(arguments) }.getOrElse {
        return ToolResult("Error: the arguments must be JSON with functions, x_min and x_max. Call $PlotFunctionsName again.")
    }
    val functions = request.functions.map { PlotFunction(it.expression, it.name) }
    return plotFunctions(request.title, functions, request.xMin, request.xMax).fold(
        onSuccess = { chart ->
            ToolResult("Drew ${chart.series.size} function(s) for the user. Continue the reply without listing their points.", chart)
        },
        onFailure = { error ->
            ToolResult("Error: ${error.message}. Correct the functions and call $PlotFunctionsName again.")
        },
    )
}

private val ArgumentsJson = Json { ignoreUnknownKeys = true }

@Serializable
private class PlotFunctionsArguments(
    val title: String? = null,
    val functions: List<FunctionArgument>,
    @SerialName("x_min") val xMin: Double,
    @SerialName("x_max") val xMax: Double,
)

@Serializable
private class FunctionArgument(val expression: String, val name: String? = null)

private const val PlotFunctionsParameters = """
{
  "type": "object",
  "properties": {
    "title": {"type": "string", "description": "A short title for the graph."},
    "functions": {
      "type": "array",
      "minItems": 1,
      "maxItems": 3,
      "description": "The functions to draw on the same x-axis.",
      "items": {
        "type": "object",
        "properties": {
          "expression": {"type": "string", "description": "The right side of y = f(x), in x only, such as sqrt(4 - x^2). A leading 'y =' is allowed."},
          "name": {"type": "string", "description": "The legend name. Defaults to the expression."}
        },
        "required": ["expression"]
      }
    },
    "x_min": {"type": "number", "description": "The left end of the x range, from -1000 to 1000."},
    "x_max": {"type": "number", "description": "The right end of the x range, from -1000 to 1000, at least 0.02 more than x_min."}
  },
  "required": ["functions", "x_min", "x_max"]
}
"""
