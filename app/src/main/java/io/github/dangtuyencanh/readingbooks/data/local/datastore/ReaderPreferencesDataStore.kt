package io.github.dangtuyencanh.readingbooks.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.readerDataStore by preferencesDataStore(name = "reader_prefs")

@Singleton
class ReaderPreferencesDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME = stringPreferencesKey("reader_theme")
        val FONT_SCALE = floatPreferencesKey("reader_font_scale")
        val FONT_KEY = stringPreferencesKey("reader_font")
        val LINE_SPACING = floatPreferencesKey("reader_line_spacing")
        val H_MARGIN_DP = intPreferencesKey("reader_margin_dp")
        val V_MARGIN_DP = intPreferencesKey("reader_vertical_margin_dp")
        val PARA_SPACING_DP = intPreferencesKey("reader_para_spacing_dp")
        val FIRST_LINE_INDENT = booleanPreferencesKey("reader_first_line_indent")
        val JUSTIFIED = booleanPreferencesKey("reader_justified")
        val PAGINATED = booleanPreferencesKey("reader_paginated_mode")
        val USE_SYSTEM_BRIGHTNESS = booleanPreferencesKey("reader_use_system_brightness")
        val CUSTOM_BRIGHTNESS = floatPreferencesKey("reader_custom_brightness")
        val KEEP_SCREEN_ON = booleanPreferencesKey("reader_keep_screen_on")
        val TAP_TO_TURN_PAGE = booleanPreferencesKey("reader_tap_to_turn_page")
        val HIDE_SYSTEM_BARS = booleanPreferencesKey("reader_hide_system_bars")
        val SHOW_BOTTOM_PROGRESS = booleanPreferencesKey("reader_show_bottom_progress")
        val AUTO_SCROLL_SPEED = floatPreferencesKey("reader_auto_scroll_speed")
        val OVERLAY_TARGET_LANG = stringPreferencesKey("reader_overlay_target_lang")
        val PDF_ORIGINAL_PAGE_MODE = booleanPreferencesKey("reader_pdf_original_page_mode")
    }

    val styleConfigFlow: Flow<ReaderStyleConfig> = context.readerDataStore.data.map { p ->
        ReaderStyleConfig(
            themeKey = p[Keys.THEME] ?: "sepia",
            fontScale = (p[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.75f, 2.0f),
            fontKey = p[Keys.FONT_KEY] ?: "serif",
            lineSpacingMultiplier = (p[Keys.LINE_SPACING] ?: 1.6f).coerceIn(1.2f, 2.2f),
            horizontalMarginDp = (p[Keys.H_MARGIN_DP] ?: 20).coerceIn(8, 40),
            verticalMarginDp = (p[Keys.V_MARGIN_DP] ?: 16).coerceIn(4, 40),
            paragraphSpacingDp = (p[Keys.PARA_SPACING_DP] ?: 10).coerceIn(0, 28),
            firstLineIndent = p[Keys.FIRST_LINE_INDENT] ?: true,
            justified = p[Keys.JUSTIFIED] ?: false,
            paginatedMode = p[Keys.PAGINATED] ?: false,
            useSystemBrightness = p[Keys.USE_SYSTEM_BRIGHTNESS] ?: true,
            customBrightness = (p[Keys.CUSTOM_BRIGHTNESS] ?: 0.65f).coerceIn(0.05f, 1.0f),
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: false,
            tapToTurnPage = p[Keys.TAP_TO_TURN_PAGE] ?: true,
            hideSystemBars = p[Keys.HIDE_SYSTEM_BARS] ?: true,
            showBottomProgress = p[Keys.SHOW_BOTTOM_PROGRESS] ?: true,
            autoScrollSpeed = (p[Keys.AUTO_SCROLL_SPEED] ?: 1.0f).coerceIn(0.5f, 3.0f),
            overlayTargetLang = p[Keys.OVERLAY_TARGET_LANG] ?: "vi",
            pdfOriginalPageMode = p[Keys.PDF_ORIGINAL_PAGE_MODE] ?: false
        )
    }

    suspend fun save(config: ReaderStyleConfig) {
        context.readerDataStore.edit { p ->
            p[Keys.THEME] = config.themeKey
            p[Keys.FONT_SCALE] = config.fontScale.coerceIn(0.75f, 2.0f)
            p[Keys.FONT_KEY] = config.fontKey
            p[Keys.LINE_SPACING] = config.lineSpacingMultiplier.coerceIn(1.2f, 2.2f)
            p[Keys.H_MARGIN_DP] = config.horizontalMarginDp.coerceIn(8, 40)
            p[Keys.V_MARGIN_DP] = config.verticalMarginDp.coerceIn(4, 40)
            p[Keys.PARA_SPACING_DP] = config.paragraphSpacingDp.coerceIn(0, 28)
            p[Keys.FIRST_LINE_INDENT] = config.firstLineIndent
            p[Keys.JUSTIFIED] = config.justified
            p[Keys.PAGINATED] = config.paginatedMode
            p[Keys.USE_SYSTEM_BRIGHTNESS] = config.useSystemBrightness
            p[Keys.CUSTOM_BRIGHTNESS] = config.customBrightness.coerceIn(0.05f, 1.0f)
            p[Keys.KEEP_SCREEN_ON] = config.keepScreenOn
            p[Keys.TAP_TO_TURN_PAGE] = config.tapToTurnPage
            p[Keys.HIDE_SYSTEM_BARS] = config.hideSystemBars
            p[Keys.SHOW_BOTTOM_PROGRESS] = config.showBottomProgress
            p[Keys.AUTO_SCROLL_SPEED] = config.autoScrollSpeed.coerceIn(0.5f, 3.0f)
            p[Keys.OVERLAY_TARGET_LANG] = config.overlayTargetLang
            p[Keys.PDF_ORIGINAL_PAGE_MODE] = config.pdfOriginalPageMode
        }
    }

    suspend fun update(transform: (ReaderStyleConfig) -> ReaderStyleConfig) {
        context.readerDataStore.edit { p ->
            val current = ReaderStyleConfig(
                themeKey = p[Keys.THEME] ?: "sepia",
                fontScale = p[Keys.FONT_SCALE] ?: 1.0f,
                fontKey = p[Keys.FONT_KEY] ?: "serif",
                lineSpacingMultiplier = p[Keys.LINE_SPACING] ?: 1.6f,
                horizontalMarginDp = p[Keys.H_MARGIN_DP] ?: 20,
                verticalMarginDp = p[Keys.V_MARGIN_DP] ?: 16,
                paragraphSpacingDp = p[Keys.PARA_SPACING_DP] ?: 10,
                firstLineIndent = p[Keys.FIRST_LINE_INDENT] ?: true,
                justified = p[Keys.JUSTIFIED] ?: false,
                paginatedMode = p[Keys.PAGINATED] ?: false,
                useSystemBrightness = p[Keys.USE_SYSTEM_BRIGHTNESS] ?: true,
                customBrightness = p[Keys.CUSTOM_BRIGHTNESS] ?: 0.65f,
                keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: false,
                tapToTurnPage = p[Keys.TAP_TO_TURN_PAGE] ?: true,
                hideSystemBars = p[Keys.HIDE_SYSTEM_BARS] ?: true,
                showBottomProgress = p[Keys.SHOW_BOTTOM_PROGRESS] ?: true,
                autoScrollSpeed = p[Keys.AUTO_SCROLL_SPEED] ?: 1.0f,
                overlayTargetLang = p[Keys.OVERLAY_TARGET_LANG] ?: "vi",
                pdfOriginalPageMode = p[Keys.PDF_ORIGINAL_PAGE_MODE] ?: false
            )
            val next = transform(current)
            p[Keys.THEME] = next.themeKey
            p[Keys.FONT_SCALE] = next.fontScale.coerceIn(0.75f, 2.0f)
            p[Keys.FONT_KEY] = next.fontKey
            p[Keys.LINE_SPACING] = next.lineSpacingMultiplier.coerceIn(1.2f, 2.2f)
            p[Keys.H_MARGIN_DP] = next.horizontalMarginDp.coerceIn(8, 40)
            p[Keys.V_MARGIN_DP] = next.verticalMarginDp.coerceIn(4, 40)
            p[Keys.PARA_SPACING_DP] = next.paragraphSpacingDp.coerceIn(0, 28)
            p[Keys.FIRST_LINE_INDENT] = next.firstLineIndent
            p[Keys.JUSTIFIED] = next.justified
            p[Keys.PAGINATED] = next.paginatedMode
            p[Keys.USE_SYSTEM_BRIGHTNESS] = next.useSystemBrightness
            p[Keys.CUSTOM_BRIGHTNESS] = next.customBrightness.coerceIn(0.05f, 1.0f)
            p[Keys.KEEP_SCREEN_ON] = next.keepScreenOn
            p[Keys.TAP_TO_TURN_PAGE] = next.tapToTurnPage
            p[Keys.HIDE_SYSTEM_BARS] = next.hideSystemBars
            p[Keys.SHOW_BOTTOM_PROGRESS] = next.showBottomProgress
            p[Keys.AUTO_SCROLL_SPEED] = next.autoScrollSpeed.coerceIn(0.5f, 3.0f)
            p[Keys.OVERLAY_TARGET_LANG] = next.overlayTargetLang
            p[Keys.PDF_ORIGINAL_PAGE_MODE] = next.pdfOriginalPageMode
        }
    }
}
