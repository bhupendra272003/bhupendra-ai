package com.vyronai.mobile.models

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException

/** SAF adapter: copies a single user-selected document into app-private storage. */
class AndroidModelImportRepository(
    context: Context,
    private val store: ModelAssetStore,
) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    suspend fun importDocument(
        uri: Uri,
        expectedSha256: String? = null,
    ): ModelImportResult {
        return try {
            val details = queryDocumentDetails(uri)
            val input = resolver.openInputStream(uri)
                ?: return ModelImportResult.Failed("Android could not open the selected document")
            store.import(
                input = input,
                sourceName = details.first,
                declaredSizeBytes = details.second,
                expectedSha256 = expectedSha256,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ModelImportResult.Failed(error.message ?: "Unable to read the selected document")
        }
    }

    private fun queryDocumentDetails(uri: Uri): Pair<String, Long?> {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val name = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                    val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else null
                    return (name ?: "Imported model") to size
                }
            }
        return "Imported model" to null
    }
}
