package io.github.dangtuyencanh.readingbooks.data.repository

import android.net.Uri
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.CustomFontDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.CustomFontEntity
import io.github.dangtuyencanh.readingbooks.data.local.storage.LocalBookStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FontsRepository @Inject constructor(
    private val customFontDao: CustomFontDao,
    private val storageManager: LocalBookStorageManager
) {
    fun observeAllFonts(): Flow<List<CustomFontEntity>> = customFontDao.observeAllFonts()

    suspend fun importFont(uri: Uri): CustomFontEntity = storageManager.importCustomFontFromUri(uri)

    suspend fun deleteFont(font: CustomFontEntity) = withContext(Dispatchers.IO) {
        customFontDao.deleteFontById(font.id)
        storageManager.deleteCustomFontFile(font)
    }
}
