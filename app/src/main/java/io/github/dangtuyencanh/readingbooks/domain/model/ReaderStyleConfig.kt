package io.github.dangtuyencanh.readingbooks.domain.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class ReaderThemePalette(
    val id: String,
    val isDark: Boolean,
    val bgColor: Color,
    val chromeBgColor: Color,
    val chromeDividerColor: Color,
    val cardBgColor: Color,
    val cardStrokeColor: Color,
    val primaryTextColor: Color,
    val secondaryTextColor: Color,
    val textColor: Color,
    val accentColor: Color,
    val highlightBgColor: Color,
    val ttsHighlightBgColor: Color
)

@Immutable
data class ReaderStyleConfig(
    val themeKey: String = "sepia",
    val fontScale: Float = 1.0f,
    val fontKey: String = "serif",
    val lineSpacingMultiplier: Float = 1.6f,
    val horizontalMarginDp: Int = 20,
    val verticalMarginDp: Int = 16,
    val paragraphSpacingDp: Int = 10,
    val firstLineIndent: Boolean = true,
    val justified: Boolean = false,
    val paginatedMode: Boolean = false,
    val useSystemBrightness: Boolean = true,
    val customBrightness: Float = 0.65f,
    val keepScreenOn: Boolean = false,
    val tapToTurnPage: Boolean = true,
    val hideSystemBars: Boolean = true,
    val showBottomProgress: Boolean = true,
    val autoScrollSpeed: Float = 1.0f,
    val overlayTargetLang: String = "vi",
    val pdfOriginalPageMode: Boolean = false
) {
    fun resolvePalette(systemDark: Boolean): ReaderThemePalette {
        val effectiveKey = if (themeKey == "system") {
            if (systemDark) "dark" else "light"
        } else {
            themeKey
        }
        return paletteFor(effectiveKey)
    }

    companion object {
        val PRESET_KEYS = listOf("light", "cream", "sepia", "slate", "dark", "oled", "system")

        fun paletteFor(key: String): ReaderThemePalette = when (key) {
            "light" -> ReaderThemePalette(
                id = "light",
                isDark = false,
                bgColor = Color(0xFFFFFFFF),
                chromeBgColor = Color(0xFFF7F7F9),
                chromeDividerColor = Color(0xFFE5E7EB),
                cardBgColor = Color(0xFFFFFFFF),
                cardStrokeColor = Color(0xFFE2E8F0),
                primaryTextColor = Color(0xFF111827),
                secondaryTextColor = Color(0xFF6B7280),
                textColor = Color(0xFF1F2937),
                accentColor = Color(0xFF2563EB),
                highlightBgColor = Color(0xFFFDE68A),
                ttsHighlightBgColor = Color(0xFFBFDBFE)
            )
            "cream" -> ReaderThemePalette(
                id = "cream",
                isDark = false,
                bgColor = Color(0xFFFFF8E7),
                chromeBgColor = Color(0xFFF7EDD2),
                chromeDividerColor = Color(0xFFE5D5AE),
                cardBgColor = Color(0xFFFFFDF6),
                cardStrokeColor = Color(0xFFE5D5AE),
                primaryTextColor = Color(0xFF3B2F16),
                secondaryTextColor = Color(0xFF7A6845),
                textColor = Color(0xFF2E2410),
                accentColor = Color(0xFFB45309),
                highlightBgColor = Color(0xFFFDE68A),
                ttsHighlightBgColor = Color(0xFFFED7AA)
            )
            "slate" -> ReaderThemePalette(
                id = "slate",
                isDark = true,
                bgColor = Color(0xFF2E3440),
                chromeBgColor = Color(0xFF252A34),
                chromeDividerColor = Color(0xFF3B4252),
                cardBgColor = Color(0xFF2B303B),
                cardStrokeColor = Color(0xFF434C5E),
                primaryTextColor = Color(0xFFECEFF4),
                secondaryTextColor = Color(0xFFA3B1C6),
                textColor = Color(0xFFE5E9F0),
                accentColor = Color(0xFF88C0D0),
                highlightBgColor = Color(0xFF4C566A),
                ttsHighlightBgColor = Color(0xFF3B536E)
            )
            "dark" -> ReaderThemePalette(
                id = "dark",
                isDark = true,
                bgColor = Color(0xFF141517),
                chromeBgColor = Color(0xFF1D1E22),
                chromeDividerColor = Color(0xFF2E3036),
                cardBgColor = Color(0xFF1E2024),
                cardStrokeColor = Color(0xFF32353D),
                primaryTextColor = Color(0xFFF3F4F6),
                secondaryTextColor = Color(0xFF9CA3AF),
                textColor = Color(0xFFE2E4E9),
                accentColor = Color(0xFF60A5FA),
                highlightBgColor = Color(0xFF78350F),
                ttsHighlightBgColor = Color(0xFF1E3A5F)
            )
            "oled", "midnight" -> ReaderThemePalette(
                id = "oled",
                isDark = true,
                bgColor = Color(0xFF000000),
                chromeBgColor = Color(0xFF0C0D10),
                chromeDividerColor = Color(0xFF23252C),
                cardBgColor = Color(0xFF101216),
                cardStrokeColor = Color(0xFF262932),
                primaryTextColor = Color(0xFFE5E7EB),
                secondaryTextColor = Color(0xFF8E95A2),
                textColor = Color(0xFFC7CBD4),
                accentColor = Color(0xFF60A5FA),
                highlightBgColor = Color(0xFF1E40AF),
                ttsHighlightBgColor = Color(0xFF172554)
            )
            else -> ReaderThemePalette(
                id = "sepia",
                isDark = false,
                bgColor = Color(0xFFFBF0D9),
                chromeBgColor = Color(0xFFF3E5C8),
                chromeDividerColor = Color(0xFFDECAA5),
                cardBgColor = Color(0xFFFDF6E7),
                cardStrokeColor = Color(0xFFDECAA5),
                primaryTextColor = Color(0xFF4A3720),
                secondaryTextColor = Color(0xFF7D6443),
                textColor = Color(0xFF3B2B17),
                accentColor = Color(0xFF9A5B13),
                highlightBgColor = Color(0xFFFDE68A),
                ttsHighlightBgColor = Color(0xFFF5D9A6)
            )
        }
    }
}
