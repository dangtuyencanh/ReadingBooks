package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.ui.screens.library.BookCoverThumbnail
import io.github.dangtuyencanh.readingbooks.viewmodel.BookLoadingViewModel

@Composable
fun BookLoadingScreen(
    onReadyToRead: (bookId: Int, chapterIndex: Int, paragraphIndex: Int) -> Unit,
    onBack: () -> Unit,
    viewModel: BookLoadingViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(state.isReady) {
        if (state.isReady) {
            onReadyToRead(viewModel.bookId, viewModel.targetChapterIndex, viewModel.targetParagraphIndex)
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            state.book?.let { book ->
                BookCoverThumbnail(
                    coverPath = book.coverImagePath,
                    formatCode = book.fileFormat,
                    modifier = Modifier
                        .width(132.dp)
                        .aspectRatio(2f / 3f)
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (state.errorMessage == null) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.reader_preparing_chapters),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = state.errorMessage?.asString().orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = viewModel::load) {
                    Text(stringResource(R.string.btn_retry))
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onBack) {
                    Text(stringResource(R.string.btn_back))
                }
            }
        }
    }
}
