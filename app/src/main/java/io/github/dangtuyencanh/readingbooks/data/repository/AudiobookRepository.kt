package io.github.dangtuyencanh.readingbooks.data.repository

import android.net.Uri
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AudiobookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.LocalAudiobookEntity
import io.github.dangtuyencanh.readingbooks.data.local.storage.LocalBookStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudiobookRepository @Inject constructor(
    private val audiobookDao: AudiobookDao,
    private val storageManager: LocalBookStorageManager
) {
    fun observeAll(): Flow<List<LocalAudiobookEntity>> = audiobookDao.observeAll()

    suspend fun getById(id: Long): LocalAudiobookEntity? = audiobookDao.getById(id)

    suspend fun importAudiobook(uri: Uri): LocalAudiobookEntity = storageManager.importAudiobookFromUri(uri)

    suspend fun savePosition(id: Long, positionMs: Long, durationMs: Long) {
        audiobookDao.updatePlaybackPosition(
            id = id,
            positionMs = positionMs,
            durationMs = durationMs,
            lastListenedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateSpeed(id: Long, speed: Float) = audiobookDao.updateSpeed(id, speed)

    suspend fun toggleFavorite(id: Long, current: Boolean) = audiobookDao.updateFavorite(id, !current)

    suspend fun deleteAudiobook(entity: LocalAudiobookEntity) = withContext(Dispatchers.IO) {
        audiobookDao.deleteById(entity.id)
        storageManager.deleteAudiobookFiles(entity)
    }
}
