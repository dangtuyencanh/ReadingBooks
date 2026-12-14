package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.AiChatMessageEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookmarkEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.viewmodel.BookSearchHit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TocAndAnnotationsSheet(
    chapters: List<Chapter>,
    currentChapterIndex: Int,
    bookmarks: List<BookmarkEntity>,
    highlights: List<HighlightEntity>,
    onSelectChapter: (Int) -> Unit,
    onJumpTo: (chapterIndex: Int, paragraphIndex: Int) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDeleteHighlight: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.reader_toc)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("${stringResource(R.string.reader_bookmarks)} (${bookmarks.size})") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("${stringResource(R.string.reader_highlights)} (${highlights.size})") })
            }

            when (tab) {
                0 -> LazyColumn(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                    items(chapters, key = { it.chapterIndex }) { ch ->
                        val active = ch.chapterIndex == currentChapterIndex
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = ch.title,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .clickable { onDismiss(); onSelectChapter(ch.chapterIndex) }
                                .padding(start = (ch.depth * 14).dp)
                        )
                    }
                }
                1 -> LazyColumn(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                    items(bookmarks, key = { it.id }) { bm ->
                        ListItem(
                            headlineContent = {
                                Text(bm.chapterTitle.ifBlank { stringResource(R.string.reader_chapter_number, bm.chapterIndex + 1) })
                            },
                            supportingContent = { Text(bm.snippet, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            trailingContent = {
                                IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.reader_delete_bookmark))
                                }
                            },
                            modifier = Modifier.clickable { onDismiss(); onJumpTo(bm.chapterIndex, bm.paragraphIndex) }
                        )
                    }
                }
                2 -> LazyColumn(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                    items(highlights, key = { it.id }) { hl ->
                        ListItem(
                            headlineContent = { Text(hl.selectedText, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = if (hl.note.isNotBlank()) {
                                { Text(stringResource(R.string.reader_note_prefix, hl.note), maxLines = 2) }
                            } else null,
                            trailingContent = {
                                IconButton(onClick = { onDeleteHighlight(hl.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.reader_delete_highlight))
                                }
                            },
                            modifier = Modifier.clickable { onDismiss(); onJumpTo(hl.chapterIndex, hl.paragraphIndex) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSearchSheet(
    hits: List<BookSearchHit>,
    onSearch: (String) -> Unit,
    onJumpTo: (chapterIndex: Int, paragraphIndex: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(stringResource(R.string.reader_search), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it)
                },
                placeholder = { Text(stringResource(R.string.reader_search_placeholder)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                items(hits) { hit ->
                    ListItem(
                        headlineContent = { Text(hit.chapterTitle, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                        supportingContent = { Text("…${hit.snippet}…", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable { onDismiss(); onJumpTo(hit.chapterIndex, hit.paragraphIndex) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParagraphActionSheet(
    paragraph: Paragraph,
    onHighlight: (colorHex: String, note: String) -> Unit,
    onBookmark: () -> Unit,
    onOpenAiDictionary: (String) -> Unit,
    onPlayTtsFromHere: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableStateOf(HighlightEntity.COLOR_YELLOW) }
    var noteText by remember { mutableStateOf("") }
    val palette = listOf(
        HighlightEntity.COLOR_YELLOW to Color(0xFFFEF08A),
        HighlightEntity.COLOR_GREEN to Color(0xFFBBF7D0),
        HighlightEntity.COLOR_BLUE to Color(0xFFBFDBFE),
        HighlightEntity.COLOR_PINK to Color(0xFFFBCFE8)
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = paragraph.fullText,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                palette.forEach { (hex, col) ->
                    Box(
                        modifier = Modifier
                            .size(if (selectedColor == hex) 38.dp else 32.dp)
                            .clip(CircleShape)
                            .background(col)
                            .clickable { selectedColor = hex }
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(onClick = { onHighlight(selectedColor, noteText); onDismiss() }) {
                    Text(stringResource(R.string.reader_highlight_title))
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                placeholder = { Text(stringResource(R.string.reader_highlight_note_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            ListItem(
                headlineContent = { Text(stringResource(R.string.reader_bookmark_paragraph)) },
                leadingContent = { Icon(Icons.Rounded.BookmarkAdd, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onBookmark() }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.ai_dictionary_title)) },
                leadingContent = { Icon(Icons.Rounded.Translate, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onOpenAiDictionary(paragraph.fullText.take(600)) }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.reader_listen_tts_from_here)) },
                leadingContent = { Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onPlayTtsFromHere() }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderAiChatSheet(
    messages: List<AiChatMessageEntity>,
    isThinking: Boolean,
    onSendQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 560.dp)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.reader_ai_assistant), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (messages.isNotEmpty()) {
                    TextButton(onClick = onClearChat) { Text(stringResource(R.string.reader_ai_clear)) }
                }
            }

            val summarizePrompt = stringResource(R.string.reader_ai_summarize_prompt)
            val charactersPrompt = stringResource(R.string.reader_ai_characters_prompt)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { onSendQuestion(summarizePrompt) },
                    label = { Text(stringResource(R.string.reader_ai_summarize_chapter)) }
                )
                AssistChip(
                    onClick = { onSendQuestion(charactersPrompt) },
                    label = { Text(stringResource(R.string.reader_ai_characters)) }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isUser = msg.role == "user"
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Surface(
                            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                val isErrorMsg = !isUser && msg.engineName == "ERROR"
                                val displayText = if (isErrorMsg) {
                                    val detail = msg.content.ifBlank { stringResource(R.string.ai_request_failed) }
                                    stringResource(R.string.reader_error_prefix, detail)
                                } else msg.content
                                Text(displayText, style = MaterialTheme.typography.bodyMedium)
                                if (!isUser && msg.engineName.isNotBlank()) {
                                    Text(
                                        text = if (isErrorMsg) stringResource(R.string.ai_error_label) else msg.engineName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                if (isThinking) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.reader_ai_thinking), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(stringResource(R.string.reader_ai_ask_story_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = input.isNotBlank() && !isThinking,
                    onClick = {
                        onSendQuestion(input)
                        input = ""
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.reader_ai_send))
                }
            }
        }
    }
}
