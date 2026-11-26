package com.example.math

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

data class HandwritingCandidate(
    val display: String,
    val latex: String,
    val label: String,
)

/**
 * Lightweight on-device geometric stroke recognizer for common secondary-school math symbols.
 * Evaluates bounding box aspect ratios, stroke counts, intersections, closures, and directional
 * turns directly on touch polylines — 100% offline with zero latency.
 */
object HandwritingRecognizer {

    fun recognize(strokes: List<List<Offset>>): List<HandwritingCandidate> {
        val valid = strokes.filter { it.size >= 2 }
        if (valid.isEmpty()) return emptyList()

        val allPoints = valid.flatten()
        val minX = allPoints.minOf { it.x }
        val maxX = allPoints.maxOf { it.x }
        val minY = allPoints.minOf { it.y }
        val maxY = allPoints.maxOf { it.y }
        val width = max(maxX - minX, 1f)
        val height = max(maxY - minY, 1f)
        val aspect = width / height

        val candidates = mutableListOf<HandwritingCandidate>()

        when (valid.size) {
            1 -> {
                val s = valid[0]
                val start = s.first()
                val end = s.last()
                val dx = end.x - start.x
                val dy = end.y - start.y
                val pathLen = strokeLength(s)
                val endDist = hypot(dx, dy)
                val closedRatio = endDist / max(pathLen, 1f)
                val turns = countVerticalDirectionChanges(s)

                when {
                    // Horizontal line -> fraction or minus
                    aspect > 2.4f && abs(dx) > width * 0.7f -> {
                        candidates.add(HandwritingCandidate("a/b", "\\frac{}{}", "Phân số"))
                        candidates.add(HandwritingCandidate("−", "-", "Dấu trừ"))
                        candidates.add(HandwritingCandidate("→", "\\to ", "Mũi tên"))
                    }
                    // Tall narrow vertical S-like curve -> integral
                    aspect < 0.55f && height > 60f -> {
                        candidates.add(HandwritingCandidate("∫", "\\int_{a}^{b} ", "Tích phân"))
                        candidates.add(HandwritingCandidate("|x|", "|x|", "Trị tuyệt đối"))
                        candidates.add(HandwritingCandidate("1", "1", "Số 1"))
                    }
                    // Closed single loop -> 0, alpha, infinity, circle/degree
                    closedRatio < 0.25f -> {
                        if (aspect > 1.35f) {
                            candidates.add(HandwritingCandidate("∞", "\\infty", "Vô cực"))
                            candidates.add(HandwritingCandidate("α", "\\alpha", "Alpha"))
                            candidates.add(HandwritingCandidate("0", "0", "Số 0"))
                        } else {
                            candidates.add(HandwritingCandidate("0", "0", "Số 0"))
                            candidates.add(HandwritingCandidate("Δ", "\\Delta", "Delta"))
                            candidates.add(HandwritingCandidate("α", "\\alpha", "Alpha"))
                        }
                    }
                    // Checkmark / radical shape (goes down-right, then up-right, then flat right)
                    turns >= 2 && end.x > start.x && end.y <= minY + height * 0.45f -> {
                        candidates.add(HandwritingCandidate("√", "\\sqrt{}", "Căn bậc hai"))
                        candidates.add(HandwritingCandidate("∑", "\\sum_{i=1}^{n}", "Tổng Sigma"))
                        candidates.add(HandwritingCandidate("v", "v", "Biến v"))
                    }
                    // Sigma-like zigzag (starts right, goes left/middle, then right)
                    turns >= 2 -> {
                        candidates.add(HandwritingCandidate("∑", "\\sum_{i=1}^{n}", "Tổng Sigma"))
                        candidates.add(HandwritingCandidate("√", "\\sqrt{}", "Căn bậc hai"))
                        candidates.add(HandwritingCandidate("Δ", "\\Delta", "Delta"))
                    }
                    // Angle-like (< or > or L)
                    else -> {
                        candidates.add(HandwritingCandidate("∠", "\\angle ", "Góc"))
                        candidates.add(HandwritingCandidate("∈", "\\in ", "Thuộc"))
                        candidates.add(HandwritingCandidate("≤", "\\le ", "Nhỏ hơn bằng"))
                    }
                }
            }
            2 -> {
                val s1 = valid[0]
                val s2 = valid[1]
                val a1 = strokeAngleDeg(s1)
                val a2 = strokeAngleDeg(s2)
                val horiz1 = abs(a1) < 25f || abs(a1) > 155f
                val horiz2 = abs(a2) < 25f || abs(a2) > 155f
                val vert1 = abs(abs(a1) - 90f) < 25f
                val vert2 = abs(abs(a2) - 90f) < 25f

                when {
                    // Two horizontal parallel lines -> '=' or '⇔'
                    horiz1 && horiz2 -> {
                        candidates.add(HandwritingCandidate("=", "=", "Dấu bằng"))
                        candidates.add(HandwritingCandidate("⇔", "\\Leftrightarrow ", "Tương đương"))
                        candidates.add(HandwritingCandidate("⇒", "\\Rightarrow ", "Suy ra"))
                        candidates.add(HandwritingCandidate("≈", "\\approx ", "Xấp xỉ"))
                    }
                    // One horizontal + one vertical -> '+' or '⊥'
                    (horiz1 && vert2) || (vert1 && horiz2) -> {
                        val hStroke = if (horiz1) s1 else s2
                        val vStroke = if (vert1) s1 else s2
                        val hAvgY = (hStroke.first().y + hStroke.last().y) / 2f
                        val vBottomY = max(vStroke.first().y, vStroke.last().y)
                        if (abs(hAvgY - vBottomY) < height * 0.28f) {
                            candidates.add(HandwritingCandidate("⊥", "\\perp ", "Vuông góc"))
                            candidates.add(HandwritingCandidate("+", "+", "Dấu cộng"))
                        } else {
                            candidates.add(HandwritingCandidate("+", "+", "Dấu cộng"))
                            candidates.add(HandwritingCandidate("⊥", "\\perp ", "Vuông góc"))
                            candidates.add(HandwritingCandidate("±", "\\pm ", "Cộng trừ"))
                        }
                    }
                    // Two vertical parallel lines -> '∥'
                    vert1 && vert2 -> {
                        candidates.add(HandwritingCandidate("∥", "\\parallel ", "Song song"))
                        candidates.add(HandwritingCandidate("|x|", "|x|", "Trị tuyệt đối"))
                    }
                    // Two crossing diagonal strokes -> 'x' or '×'
                    else -> {
                        candidates.add(HandwritingCandidate("x", "x", "Biến x"))
                        candidates.add(HandwritingCandidate("×", "\\times ", "Dấu nhân"))
                        candidates.add(HandwritingCandidate("≠", "\\ne ", "Khác"))
                        candidates.add(HandwritingCandidate("π", "\\pi", "Số Pi"))
                    }
                }
            }
            else -> {
                // 3+ strokes -> pi, !=, <=>, triangle, integral/fraction, vector
                if (aspect > 1.2f) {
                    candidates.add(HandwritingCandidate("π", "\\pi", "Số Pi"))
                    candidates.add(HandwritingCandidate("≠", "\\ne ", "Khác"))
                    candidates.add(HandwritingCandidate("⇔", "\\Leftrightarrow ", "Tương đương"))
                    candidates.add(HandwritingCandidate("→AB", "\\overrightarrow{AB}", "Vectơ AB"))
                } else {
                    candidates.add(HandwritingCandidate("△", "\\triangle ", "Tam giác"))
                    candidates.add(HandwritingCandidate("Δ", "\\Delta", "Delta"))
                    candidates.add(HandwritingCandidate("∀", "\\forall ", "Với mọi"))
                    candidates.add(HandwritingCandidate("∃", "\\exists ", "Tồn tại"))
                }
            }
        }

        return candidates.distinctBy { it.latex }.take(4)
    }

    private fun strokeLength(pts: List<Offset>): Float {
        var len = 0f
        for (i in 1 until pts.size) {
            len += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        return len
    }

    private fun strokeAngleDeg(pts: List<Offset>): Float {
        val dx = pts.last().x - pts.first().x
        val dy = pts.last().y - pts.first().y
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    private fun countVerticalDirectionChanges(pts: List<Offset>): Int {
        var changes = 0
        var lastDir = 0
        var anchorY = pts.first().y
        for (i in 1 until pts.size) {
            val diff = pts[i].y - anchorY
            if (abs(diff) > 12f) {
                val dir = if (diff > 0) 1 else -1
                if (lastDir != 0 && dir != lastDir) changes++
                lastDir = dir
                anchorY = pts[i].y
            }
        }
        return changes
    }
}
