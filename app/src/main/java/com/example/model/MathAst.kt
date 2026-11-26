package com.example.model

sealed interface MathNode {
    data class Row(val children: List<MathNode>) : MathNode

    data class Identifier(val text: String, val italic: Boolean = true) : MathNode

    data class NumberNode(val text: String) : MathNode

    data class Operator(val symbol: String) : MathNode

    data class Text(val text: String, val isBold: Boolean = false) : MathNode

    data class Space(val emWidth: Float = 0.25f) : MathNode

    data class Fraction(
        val numerator: MathNode,
        val denominator: MathNode,
    ) : MathNode

    data class Sqrt(
        val radicand: MathNode,
        val index: MathNode? = null,
    ) : MathNode

    data class SubSup(
        val base: MathNode,
        val sub: MathNode? = null,
        val sup: MathNode? = null,
    ) : MathNode

    data class BigOp(
        val symbol: String, // "∫", "∑", "∏", "lim"
        val lower: MathNode? = null,
        val upper: MathNode? = null,
        val isWordOperator: Boolean = false, // true for lim, max, min
    ) : MathNode

    data class Delimited(
        val left: String,  // "(", "[", "{", "|", ""
        val right: String, // ")", "]", "}", "|", ""
        val content: MathNode,
    ) : MathNode

    data class Accent(
        val type: AccentType,
        val base: MathNode,
    ) : MathNode

    data class Matrix(
        val rows: List<List<MathNode>>,
        val leftDelim: String = "(",
        val rightDelim: String = ")",
        val isCases: Boolean = false,
        val isAligned: Boolean = false,
    ) : MathNode
}

enum class AccentType {
    VEC,
    OVERARROW,
    OVERLINE,
    HAT,
    WIDEHAT,
    TILDE,
}
