package com.everydaytracker.app.ui.mood

import androidx.compose.ui.graphics.Color
import com.everydaytracker.app.mood.MoodRating

/**
 * Pixy's three UI-exposed mood color scales (keys persisted, never rename).
 * Values are ColorBrewer RdYlGn-family 7-step ramps, worst -> best.
 */
object MoodColors {
    private val RDYLGN = listOf(0xFFD73027, 0xFFF46D43, 0xFFFDAE61, 0xFFFFFFBF, 0xFFA6D96A, 0xFF66BD63, 0xFF1A9850)
    private val RDYG = listOf(0xFFD73027, 0xFFFC8D59, 0xFFFEE090, 0xFFFFFFBF, 0xFFD9EF8B, 0xFF91CF60, 0xFF1A9850)
    private val RDYLGN_OLD = listOf(0xFFD53E4F, 0xFFF46D43, 0xFFFDAE61, 0xFFFEF0A0, 0xFFABDDA4, 0xFF66C2A5, 0xFF3288BD)

    fun scale(scaleKey: String): List<Color> = when (scaleKey) {
        "rdyg" -> RDYG.map { Color(it) }
        "rdylgn_old" -> RDYLGN_OLD.map { Color(it) }
        else -> RDYLGN.map { Color(it) }
    }

    /** Index 0 = Terrible ... 6 = Excellent. */
    fun colorFor(scaleKey: String, rating: MoodRating): Color = scale(scaleKey)[rating.numeric]

    fun onColor(bg: Color): Color {
        val lum = 0.299 * bg.red + 0.587 * bg.green + 0.114 * bg.blue
        return if (lum > 0.6) Color(0xFF1A1A1A) else Color.White
    }

    /** The 18 named tag colors (Pixy) mapped to hex. */
    val TAG_COLORS: Map<String, Color> = mapOf(
        "slate" to Color(0xFF64748B), "gray" to Color(0xFF6B7280), "zinc" to Color(0xFF71717A),
        "neutral" to Color(0xFF737373), "stone" to Color(0xFF78716C), "red" to Color(0xFFEF4444),
        "orange" to Color(0xFFF97316), "amber" to Color(0xFFF59E0B), "yellow" to Color(0xFFEAB308),
        "lime" to Color(0xFF84CC16), "green" to Color(0xFF22C55E), "emerald" to Color(0xFF10B981),
        "teal" to Color(0xFF14B8A6), "cyan" to Color(0xFF06B6D4), "sky" to Color(0xFF0EA5E9),
        "blue" to Color(0xFF3B82F6), "indigo" to Color(0xFF6366F1), "violet" to Color(0xFF8B5CF6),
        "purple" to Color(0xFFA855F7), "fuchsia" to Color(0xFFD946EF), "pink" to Color(0xFFEC4899),
        "rose" to Color(0xFFF43F5E)
    )

    fun tagColor(name: String): Color = TAG_COLORS[name] ?: Color(0xFF64748B)
}
