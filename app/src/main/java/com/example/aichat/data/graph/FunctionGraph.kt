package com.example.aichat.data.graph

import com.example.aichat.ui.reply.ChartSeries
import com.example.aichat.ui.reply.ChartSpec
import com.example.aichat.ui.reply.ChartType
import com.example.aichat.ui.reply.MaxChartSeries
import com.example.aichat.ui.reply.MaxNumericX
import com.example.aichat.ui.reply.roundToFourDecimals
import com.notkamui.keval.CompiledExpression
import com.notkamui.keval.Keval
import com.notkamui.keval.KevalBuilder
import com.notkamui.keval.KevalException
import com.notkamui.keval.KevalNumbers
import com.notkamui.keval.KevalZeroDivisionException
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The most points sampled for each function, evenly spaced across the x-range. */
internal const val SamplesPerFunction = 200

/** The shortest x-range that still gives [SamplesPerFunction] distinct x values after rounding to four decimals. */
private const val MinXRange = 0.02

private const val MaxExpressionLength = 200
private const val MaxTitleLength = 80

/** Strips a leading `y =` so that the model may write either `y = sqrt(x)` or `sqrt(x)`. */
private val YPrefix = Regex("""^\s*y\s*=""")

/**
 * A minus sign in front of an operand that is raised to a power, such as the one in `-x^2`. Keval applies a prefix minus
 * to the operand before the power, so `-x^2` means `(-x)^2`; such an expression is refused rather than plotted wrongly.
 */
private val MinusBeforePower = Regex(
    """(?:^|[-+*/^(,])\s*-\s*(?:[A-Za-z_]\w*(?:\((?:[^()]|\([^()]*\))*\))?|[0-9.]+|\((?:[^()]|\([^()]*\))*\))\s*\^"""
)

/** One function y = f(x). [name] labels its curve in the legend; the expression is used when [name] is blank. */
internal data class PlotFunction(val expression: String, val name: String? = null)

/**
 * The evaluator of plotted expressions. It is an allow-list: the operators `+ - * / ^`, the functions of [plotFunctions]
 * and the constants `pi` and `e`, with `x` as the only variable. Keval's default resources are not included, because
 * they contain random functions that would give a different curve each time.
 */
private val evaluator: Keval<Double> = Keval.create(KevalNumbers.real) {
    binaryOperator {
        symbol = '+'
        precedence = 2
        isLeftAssociative = true
        implementation = { a: Double, b: Double -> a + b }
    }
    binaryOperator {
        symbol = '-'
        precedence = 2
        isLeftAssociative = true
        implementation = { a: Double, b: Double -> a - b }
    }
    unaryOperator {
        symbol = '-'
        isPrefix = true
        implementation = { a: Double -> -a }
    }
    binaryOperator {
        symbol = '/'
        precedence = 3
        isLeftAssociative = true
        implementation = { a: Double, b: Double ->
            if (b == 0.0) throw KevalZeroDivisionException()
            a / b
        }
    }
    binaryOperator {
        symbol = '^'
        precedence = 4
        isLeftAssociative = false
        implementation = { a: Double, b: Double -> a.pow(b) }
    }
    unaryFunction("sin", ::sin)
    unaryFunction("cos", ::cos)
    unaryFunction("tan", ::tan)
    unaryFunction("asin", ::asin)
    unaryFunction("acos", ::acos)
    unaryFunction("atan", ::atan)
    unaryFunction("sqrt", ::sqrt)
    unaryFunction("abs", ::abs)
    unaryFunction("exp", ::exp)
    unaryFunction("ln", ::ln)
    unaryFunction("log", ::log10)
    constant {
        name = "pi"
        value = PI
    }
    constant {
        name = "e"
        value = E
    }
}

private fun KevalBuilder<Double>.unaryFunction(functionName: String, implementation: (Double) -> Double) {
    function {
        name = functionName
        arity = 1
        this.implementation = { args -> implementation(args[0]) }
    }
}

/**
 * Samples each function y = f(x) at [SamplesPerFunction] x values from [xMin] to [xMax], and returns them as a line chart
 * on a numeric x-axis with one series per function. Points where a function is undefined, such as where a square root
 * is of a negative number, are left out. Fails with a message the model can act on when a function is missing, cannot be
 * read, uses a name that is not allowed, or leaves fewer than two points in the range.
 */
internal fun plotFunctions(title: String?, functions: List<PlotFunction>, xMin: Double, xMax: Double): Result<ChartSpec> =
    runCatching {
        require(functions.size in 1..MaxChartSeries) { "Plot between 1 and $MaxChartSeries functions" }
        require(xMin.isFinite() && xMax.isFinite()) { "x_min and x_max must be numbers" }
        require(abs(xMin) <= MaxNumericX && abs(xMax) <= MaxNumericX) {
            "x_min and x_max must be between -$MaxNumericX and $MaxNumericX"
        }
        require(xMax - xMin >= MinXRange) { "x_max must be at least $MinXRange greater than x_min" }

        val series = functions.map { function ->
            val expression = function.expression.replace(YPrefix, "").trim()
            val curve = sampleCurve(compileChecked(expression), xMin, xMax)
            require(curve.x.size >= 2) { "\"$expression\" has fewer than 2 defined points between x_min and x_max" }
            ChartSeries(
                name = function.name?.trim()?.takeIf { it.isNotEmpty() } ?: expression,
                values = curve.y,
                x = curve.x,
            )
        }
        ChartSpec(
            type = ChartType.LINE,
            title = title?.trim()?.take(MaxTitleLength)?.takeIf { it.isNotEmpty() },
            series = series,
        )
    }

private fun compileChecked(expression: String): CompiledExpression<Double> {
    require(expression.isNotEmpty()) { "A function has no expression" }
    require(expression.length <= MaxExpressionLength) { "An expression is longer than $MaxExpressionLength characters" }
    require(!MinusBeforePower.containsMatchIn(expression)) {
        "\"$expression\" would be read as (-x)^2. Write a negated power with parentheses, as -(x^2)"
    }
    val compiled = try {
        evaluator.compile(expression)
    } catch (e: KevalException) {
        throw IllegalArgumentException("Cannot read \"$expression\": ${e.message}", e)
    }
    val unknownNames = compiled.variables - "x"
    require(unknownNames.isEmpty()) {
        "\"$expression\" uses ${unknownNames.first()}, but only x is allowed. Use pi, e, + - * / ^ and " +
            "sin, cos, tan, asin, acos, atan, sqrt, abs, exp, ln, log"
    }
    return compiled
}

private class Curve(val x: List<Double>, val y: List<Float>)

/** Evaluates the expression at evenly spaced x values, rounded to four decimals, and keeps the defined points. */
private fun sampleCurve(expression: CompiledExpression<Double>, xMin: Double, xMax: Double): Curve {
    val xs = mutableListOf<Double>()
    val ys = mutableListOf<Float>()
    for (index in 0 until SamplesPerFunction) {
        val x = roundToFourDecimals(xMin + (xMax - xMin) * index / (SamplesPerFunction - 1))
        if (xs.lastOrNull() == x) continue
        val y = expression.evalOrNull(mapOf("x" to x))?.toFloat() ?: continue
        if (!y.isFinite()) continue
        xs.add(x)
        ys.add(y)
    }
    return Curve(xs, ys)
}
