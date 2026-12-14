package io.github.dangtuyencanh.readingbooks.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.LibraryPrefs
import io.github.dangtuyencanh.readingbooks.data.local.datastore.LibrarySortOption
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.viewmodel.LibraryFilterState
import io.github.dangtuyencanh.readingbooks.viewmodel.LibraryListItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryDisplaySheet(
    prefs: LibraryPrefs,
    onSetGridMode: (Boolean) -> Unit,
    onSetShowProgress: (Boolean) -> Unit,
    onSetAutoHideBars: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                text = stringResource(R.string.library_display_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilterChip(
                    selected = prefs.isGridMode,
                    onClick = { onSetGridMode(true) },
                    label = { Text(stringResource(R.string.library_display_grid)) },
                    leadingIcon = { Icon(Icons.Rounded.GridView, contentDescription = null) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !prefs.isGridMode,
                    onClick = { onSetGridMode(false) },
                    label = { Text(stringResource(R.string.library_display_list)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ViewList, contentDescription = null) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = prefs.showProgress,
                        role = Role.Switch,
                        onValueChange = onSetShowProgress
                    )
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.library_show_progress),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.showProgress,
                    onCheckedChange = null
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = prefs.autoHideBars,
                        role = Role.Switch,
                        onValueChange = onSetAutoHideBars
                    )
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.library_auto_hide_bars),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.autoHideBars,
                    onCheckedChange = null
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrarySortSheet(
    selected: LibrarySortOption,
    onSelect: (LibrarySortOption) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        LibrarySortOption.NEWEST to R.string.library_sort_newest,
        LibrarySortOption.OLDEST to R.string.library_sort_oldest,
        LibrarySortOption.TITLE_AZ to R.string.library_sort_title_az,
        LibrarySortOption.AUTHOR_AZ to R.string.library_sort_author_az,
        LibrarySortOption.RECENT_READ to R.string.library_sort_recent
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = stringResource(R.string.library_sort_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            options.forEach { (opt, labelRes) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelect(opt)
                            onDismiss()
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected == opt, onClick = null)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = stringResource(labelRes), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedFilterSheet(
    filter: LibraryFilterState,
    genres: List<String>,
    onSelectFormat: (BookFileFormat?) -> Unit,
    onSelectGenre: (String?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.library_filter_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { onReset(); onDismiss() }) {
                    Text(stringResource(R.string.btn_reset))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(text = stringResource(R.string.library_filter_format), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filter.selectedFormat == null,
                    onClick = { onSelectFormat(null) },
                    label = { Text(stringResource(R.string.library_filter_all)) }
                )
                BookFileFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = filter.selectedFormat == fmt,
                        onClick = { onSelectFormat(if (filter.selectedFormat == fmt) null else fmt) },
                        label = { Text(fmt.code) }
                    )
                }
            }

            if (genres.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = stringResource(R.string.library_filter_genres), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filter.selectedGenre == null,
                        onClick = { onSelectGenre(null) },
                        label = { Text(stringResource(R.string.library_filter_all)) }
                    )
                    genres.take(18).forEach { g ->
                        FilterChip(
                            selected = filter.selectedGenre == g,
                            onClick = { onSelectGenre(if (filter.selectedGenre == g) null else g) },
                            label = { Text(g) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookOptionsSheet(
    book: BookEntity,
    onReadNow: () -> Unit,
    onListenTts: () -> Unit,
    onOpenDetail: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteRequest: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.library_resume_reading)) },
                leadingContent = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onReadNow() }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.audio_player_title)) },
                leadingContent = { Icon(Icons.Rounded.Headphones, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onListenTts() }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.library_option_details)) },
                leadingContent = { Icon(Icons.Rounded.Info, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onOpenDetail() }
            )
            ListItem(
                headlineContent = {
                    Text(
                        stringResource(
                            if (book.isFavorite) R.string.library_option_remove_favorite
                            else R.string.library_option_add_favorite
                        )
                    )
                },
                leadingContent = {
                    Icon(
                        if (book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null
                    )
                },
                modifier = Modifier.clickable { onDismiss(); onToggleFavorite() }
            )
            ListItem(
                headlineContent = {
                    Text(stringResource(R.string.btn_delete), color = MaterialTheme.colorScheme.error)
                },
                leadingContent = {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                modifier = Modifier.clickable { onDismiss(); onDeleteRequest() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesBooksSheet(
    group: LibraryListItem.SeriesGroup,
    onOpenBook: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                text = group.seriesName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = pluralStringResource(R.plurals.library_series_count, group.books.size, group.books.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 24.dp)
            ) {
                items(group.books, key = { it.book.bookId }) { bp ->
                    BookListRow(
                        item = bp,
                        showProgress = true,
                        onClick = { onDismiss(); onOpenBook(bp.book.bookId) },
                        onToggleFavorite = {},
                        onMoreClick = { onDismiss(); onOpenBook(bp.book.bookId) }
                    )
                }
            }
        }
    }
}

@Composable
fun DeleteBookConfirmDialog(
    bookTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_delete_confirm_title)) },
        text = { Text(stringResource(R.string.library_delete_confirm_msg, bookTitle)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.btn_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}
