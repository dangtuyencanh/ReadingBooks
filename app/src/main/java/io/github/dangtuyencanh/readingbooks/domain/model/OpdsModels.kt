package io.github.dangtuyencanh.readingbooks.domain.model

import androidx.annotation.StringRes
import io.github.dangtuyencanh.readingbooks.R

data class OpdsPreset(
    val name: String,
    val url: String,
    @param:StringRes val descriptionRes: Int
)

data class OpdsEntry(
    val id: String,
    val title: String,
    val author: String = "",
    val summary: String = "",
    val coverUrl: String? = null,
    val navigationUrl: String? = null,
    val acquisitionEpubUrl: String? = null,
    val isNavigation: Boolean = false
)

data class OpdsFeed(
    val title: String = "",
    val feedUrl: String = "",
    val nextPageUrl: String? = null,
    val searchUrlTemplate: String? = null,
    val entries: List<OpdsEntry> = emptyList()
) {
    companion object {
        val DEFAULT_PRESETS = listOf(
            OpdsPreset(
                name = "Standard Ebooks",
                url = "https://standardebooks.org/feeds/opds",
                descriptionRes = R.string.opds_preset_standard_desc
            ),
            OpdsPreset(
                name = "Project Gutenberg",
                url = "https://m.gutenberg.org/ebooks/search.opds/",
                descriptionRes = R.string.opds_preset_gutenberg_desc
            ),
            OpdsPreset(
                name = "Feedbooks Public Domain",
                url = "https://catalog.feedbooks.com/publicdomain/browse/top.atom",
                descriptionRes = R.string.opds_preset_feedbooks_desc
            )
        )
    }
}
