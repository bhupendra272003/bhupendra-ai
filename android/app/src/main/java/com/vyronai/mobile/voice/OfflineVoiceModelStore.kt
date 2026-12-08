package com.vyronai.mobile.voice

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Imports a user-provided Vosk language-model ZIP. Nothing is downloaded. */
class OfflineVoiceModelStore(context: Context) {
    private val app = context.applicationContext
    private val root = File(app.filesDir, "voice").apply { mkdirs() }
    private val preferences = app.getSharedPreferences("vyron_voice", Context.MODE_PRIVATE)

    fun installedModelPath(): String? =
        preferences.getString("offline_model_path", null)?.takeIf { path ->
            val directory = File(path)
            directory.isDirectory && File(directory, "am/final.mdl").isFile &&
                File(directory, "conf/model.conf").isFile
        }

    suspend fun importZip(uri: Uri): String = withContext(Dispatchers.IO) {
        val staging = File(root, "model-importing")
        val destination = File(root, "model")
        staging.deleteRecursively()
        check(staging.mkdirs()) { "Unable to create voice-model staging folder." }
        try {
            val base = staging.canonicalFile
            var totalBytes = 0L
            var entries = 0
            val input = app.contentResolver.openInputStream(uri)
                ?: error("Android could not open the selected ZIP file.")
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    require(entries <= MAX_ENTRIES) { "Voice model ZIP contains too many files." }
                    val name = entry.name.replace('\\', '/')
                    require(!name.startsWith("/") && !name.split('/').any { it == ".." }) {
                        "Unsafe path found in voice model ZIP."
                    }
                    val target = File(staging, name).canonicalFile
                    require(target.path.startsWith(base.path + File.separator)) {
                        "Voice model ZIP contains an invalid path."
                    }
                    if (entry.isDirectory) {
                        check(target.mkdirs() || target.isDirectory) { "Unable to create model folder." }
                    } else {
                        val parent = target.parentFile
                            ?: error("Voice model entry has no parent folder.")
                        check(parent.mkdirs() || parent.isDirectory) {
                            "Unable to create model subfolder."
                        }
                        target.outputStream().buffered().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                if (count == 0) continue
                                totalBytes += count
                                require(totalBytes <= MAX_UNCOMPRESSED_BYTES) {
                                    "Unpacked voice model exceeds the 300 MiB safety limit."
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }

            val modelRoot = staging.walkTopDown()
                .maxDepth(5)
                .firstOrNull { it.isDirectory &&
                    File(it, "am/final.mdl").isFile &&
                    File(it, "conf/model.conf").isFile
                } ?: error("ZIP does not contain a valid Vosk model (am/final.mdl and conf/model.conf).")

            destination.deleteRecursively()
            if (!modelRoot.renameTo(destination)) {
                // Same-filesystem rename is preferred to avoid temporarily duplicating a large model.
                val prepared = File(root, "model-ready")
                prepared.deleteRecursively()
                check(modelRoot.copyRecursively(prepared, overwrite = true)) {
                    "Unable to prepare the offline voice model."
                }
                check(prepared.renameTo(destination)) { "Unable to install offline voice model." }
            }
            val path = destination.canonicalPath
            check(preferences.edit().putString("offline_model_path", path).commit()) {
                "Could not save offline voice model selection."
            }
            path
        } finally {
            staging.deleteRecursively()
        }
    }

    companion object {
        private const val MAX_ENTRIES = 20_000
        private const val MAX_UNCOMPRESSED_BYTES = 300L * 1024L * 1024L
    }
}
