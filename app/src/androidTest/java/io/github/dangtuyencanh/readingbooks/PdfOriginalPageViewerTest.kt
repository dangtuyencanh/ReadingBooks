package io.github.dangtuyencanh.readingbooks

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.PdfOriginalPageViewer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class PdfOriginalPageViewerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pdfOriginalPageViewer_rendersSamplePdfPages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val samplePdf = File(context.cacheDir, "ui_test_sample.pdf")
        PdfDocument().apply {
            val paint = Paint().apply {
                color = Color.BLACK
                textSize = 24f
            }
            for (pageNum in 1..2) {
                val pageInfo = PdfDocument.PageInfo.Builder(400, 600, pageNum).create()
                val page = startPage(pageInfo)
                page.canvas.drawColor(Color.WHITE)
                page.canvas.drawText("Page $pageNum", 40f, 80f, paint)
                finishPage(page)
            }
            FileOutputStream(samplePdf).use { writeTo(it) }
            close()
        }

        try {
            val palette = ReaderStyleConfig.paletteFor("light")
            val style = ReaderStyleConfig(pdfOriginalPageMode = true, showBottomProgress = true)
            val expectedPageLabel = context.getString(R.string.reader_page_counter, 1, 2)

            composeRule.setContent {
                PdfOriginalPageViewer(
                    pdfFilePath = samplePdf.absolutePath,
                    currentChapterIndex = 0,
                    totalChapters = 2,
                    jumpRequestToken = 0,
                    styleConfig = style,
                    palette = palette,
                    onToggleChrome = {},
                    onShowChrome = {},
                    onHideChrome = {},
                    onPageChanged = { _, _ -> }
                )
            }

            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(androidx.compose.ui.test.hasText(expectedPageLabel))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText(expectedPageLabel).assertIsDisplayed()
        } finally {
            samplePdf.delete()
        }
    }
}
