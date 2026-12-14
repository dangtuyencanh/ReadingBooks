package io.github.dangtuyencanh.readingbooks.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.libraryDataStore by preferencesDataStore(name = "library_prefs")

enum class LibrarySortOption(val code: Int) {
    NEWEST(0),
    OLDEST(1),
    TITLE_AZ(2),
    AUTHOR_AZ(3),
    RECENT_READ(4);

    companion object {
        fun fromCode(code: Int): LibrarySortOption = entries.firstOrNull { it.code == code } ?: NEWEST
    }
}

data class LibraryPrefs(
    val isGridMode: Boolean = true,
    val showProgress: Boolean = true,
    val autoHideBars: Boolean = true,
    val sortOption: LibrarySortOption = LibrarySortOption.NEWEST
)

@Singleton
class LibraryPreferencesDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private object Keys {
        val DISPLAY_MODE = stringPreferencesKey("pref_display_mode")
        val SHOW_PROGRESS = booleanPreferencesKey("pref_show_progress")
        val AUTO_HIDE_BARS = booleanPreferencesKey("pref_auto_hide_bars")
        val SORT_TYPE = intPreferencesKey("pref_sort_type")
    }

    val libraryPrefsFlow: Flow<LibraryPrefs> = context.libraryDataStore.data.map { p ->
        LibraryPrefs(
            isGridMode = (p[Keys.DISPLAY_MODE] ?: "grid") != "list",
            showProgress = p[Keys.SHOW_PROGRESS] ?: true,
            autoHideBars = p[Keys.AUTO_HIDE_BARS] ?: true,
            sortOption = LibrarySortOption.fromCode(p[Keys.SORT_TYPE] ?: 0)
        )
    }

    suspend fun setGridMode(isGrid: Boolean) {
        context.libraryDataStore.edit { it[Keys.DISPLAY_MODE] = if (isGrid) "grid" else "list" }
    }

    suspend fun setShowProgress(show: Boolean) {
        context.libraryDataStore.edit { it[Keys.SHOW_PROGRESS] = show }
    }

    suspend fun setAutoHideBars(autoHide: Boolean) {
        context.libraryDataStore.edit { it[Keys.AUTO_HIDE_BARS] = autoHide }
    }

    suspend fun setSortOption(option: LibrarySortOption) {
        context.libraryDataStore.edit { it[Keys.SORT_TYPE] = option.code }
    }
}
