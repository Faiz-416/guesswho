package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.CharacterCard
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface ZipImportResult {
    data class Success(
        val suggestedDeckName: String,
        val cards: List<CharacterCard>,
        val totalImagesFound: Int,
        val truncatedOver24: Boolean,
    ) : ZipImportResult

    data class Error(val message: String) : ZipImportResult
}

internal data class ExtractedZipEntry(
    val relativePath: String,
    val bytes: ByteArray,
)

class ZipDeckImporter(
    private val context: Context,
    private val imageStorage: DeckImageStorage,
) {
    suspend fun importFromUri(uri: Uri): ZipImportResult = withContext(Dispatchers.IO) {
        try {
            val displayName = queryDisplayName(uri)
            val suggestedName = cleanDeckNameFromZipFilename(displayName)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                importFromStream(stream, suggestedName)
            } ?: ZipImportResult.Error("Could not open the selected ZIP file.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ZipImportResult.Error(e.localizedMessage ?: "Failed to read ZIP file.")
        }
    }

    suspend fun importFromStream(
        inputStream: InputStream,
        suggestedDeckName: String = "Imported Deck",
    ): ZipImportResult = withContext(Dispatchers.IO) {
        val imageEntries = mutableListOf<ExtractedZipEntry>()
        var namesJsonBytes: ByteArray? = null
        var namesCsvBytes: ByteArray? = null
        var manifestTxtBytes: ByteArray? = null
        var totalBytesRead = 0L

        try {
            ZipInputStream(inputStream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    try {
                        if (entry.isDirectory) continue
                        val normalizedPath = entry.name.replace('\\', '/').trim('/')
                        if (shouldIgnoreZipPath(normalizedPath)) continue

                        val baseName = normalizedPath.substringAfterLast('/').lowercase(Locale.ROOT)
                        when {
                            baseName == "names.json" -> {
                                val bytes = readEntryBounded(zip, MAX_METADATA_BYTES)
                                if (bytes != null) {
                                    totalBytesRead += bytes.size
                                    namesJsonBytes = bytes
                                }
                            }
                            baseName == "names.csv" -> {
                                val bytes = readEntryBounded(zip, MAX_METADATA_BYTES)
                                if (bytes != null) {
                                    totalBytesRead += bytes.size
                                    namesCsvBytes = bytes
                                }
                            }
                            baseName == "manifest.txt" -> {
                                val bytes = readEntryBounded(zip, MAX_METADATA_BYTES)
                                if (bytes != null) {
                                    totalBytesRead += bytes.size
                                    manifestTxtBytes = bytes
                                }
                            }
                            isSupportedImageFilename(baseName) -> {
                                if (totalBytesRead >= MAX_TOTAL_ZIP_READ_BYTES) continue
                                val bytes = readEntryBounded(zip, MAX_IMAGE_ENTRY_BYTES) ?: continue
                                totalBytesRead += bytes.size
                                imageEntries.add(
                                    ExtractedZipEntry(
                                        relativePath = normalizedPath,
                                        bytes = bytes,
                                    )
                                )
                            }
                        }
                    } finally {
                        zip.closeEntry()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext ZipImportResult.Error("Invalid or corrupted ZIP archive.")
        }

        if (imageEntries.isEmpty()) {
            return@withContext ZipImportResult.Error(
                "No valid images (.png, .jpg, .jpeg, .webp) found in this ZIP file."
            )
        }

        val nameOverrides = buildNameOverrideMap(
            namesJsonBytes = namesJsonBytes,
            namesCsvBytes = namesCsvBytes,
            manifestTxtBytes = manifestTxtBytes,
        )

        val sortedEntries = imageEntries.sortedBy { it.relativePath.lowercase(Locale.ROOT) }

        // Validate/decode and cap at 24 characters
        val cards = mutableListOf<CharacterCard>()
        var validDecodedCount = 0
        for (entry in sortedEntries) {
            val resolvedName = resolveCharacterName(entry.relativePath, nameOverrides)
            if (cards.size < MAX_CHARACTERS_PER_DECK) {
                val savedPath = imageStorage.saveCompressedBytesToLocalFile(
                    rawBytes = entry.bytes,
                    prefix = "zip",
                )
                if (savedPath != null) {
                    validDecodedCount++
                    val idx = cards.size
                    cards.add(
                        CharacterCard(
                            id = "char_${UUID.randomUUID().toString().take(8)}",
                            name = resolvedName,
                            bgHex = CARD_BG_PALETTE[idx % CARD_BG_PALETTE.size],
                            photoPath = savedPath,
                        )
                    )
                }
            } else if (imageStorage.compressAndResizeToJpeg(entry.bytes) != null) {
                validDecodedCount++
            }
        }

        if (cards.isEmpty()) {
            return@withContext ZipImportResult.Error(
                "None of the image files in this ZIP could be decoded."
            )
        }

        ZipImportResult.Success(
            suggestedDeckName = suggestedDeckName.ifBlank { "Imported Deck" },
            cards = cards,
            totalImagesFound = validDecodedCount.coerceAtLeast(cards.size),
            truncatedOver24 = validDecodedCount > MAX_CHARACTERS_PER_DECK,
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun readEntryBounded(zip: ZipInputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zip.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_CHARACTERS_PER_DECK = 24
        private const val MAX_METADATA_BYTES = 512 * 1024
        private const val MAX_IMAGE_ENTRY_BYTES = 15 * 1024 * 1024
        private const val MAX_TOTAL_ZIP_READ_BYTES = 120L * 1024L * 1024L
        private val SUPPORTED_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")
        private val SYSTEM_FILENAMES = setOf(".ds_store", "thumbs.db", "desktop.ini")
        private val CARD_BG_PALETTE = listOf("#FFEDE8", "#E4F3FF", "#ECEAE3", "#E6F2EC")

        internal fun shouldIgnoreZipPath(rawPath: String): Boolean {
            val normalized = rawPath.replace('\\', '/').trim('/')
            if (normalized.isEmpty()) return true
            val segments = normalized.split('/')
            for (segment in segments) {
                if (segment.isEmpty()) return true
                if (segment.equals("__MACOSX", ignoreCase = true)) return true
                if (segment.startsWith(".")) return true
                if (segment.lowercase(Locale.ROOT) in SYSTEM_FILENAMES) return true
            }
            return false
        }

        internal fun isSupportedImageFilename(filename: String): Boolean {
            val ext = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return ext in SUPPORTED_EXTENSIONS
        }

        internal fun cleanDeckNameFromZipFilename(displayName: String?): String {
            val raw = displayName?.substringAfterLast('/')?.trim().orEmpty()
            if (raw.isBlank()) return "Imported Deck"
            val stem = raw.substringBeforeLast('.', raw)
            val cleaned = cleanWordsAndTitleCase(stem).take(24).trim()
            return cleaned.ifBlank { "Imported Deck" }
        }

        internal fun buildNameOverrideMap(
            namesJsonBytes: ByteArray?,
            namesCsvBytes: ByteArray?,
            manifestTxtBytes: ByteArray?,
        ): Map<String, String> {
            val result = mutableMapOf<String, String>()

            fun putMapping(keyRaw: String, valueRaw: String) {
                val cleanValue = valueRaw.trim().take(16)
                if (keyRaw.isBlank() || cleanValue.isBlank()) return
                val normPath = keyRaw.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
                val baseName = normPath.substringAfterLast('/')
                val stem = baseName.substringBeforeLast('.', baseName)
                result[normPath] = cleanValue
                result.putIfAbsent(baseName, cleanValue)
                if (stem.isNotBlank()) {
                    result.putIfAbsent(stem, cleanValue)
                }
            }

            // Priority: manifest.txt -> names.csv -> names.json (later overwrites earlier)
            manifestTxtBytes?.let { bytes ->
                parseDelimitedMappings(bytes.decodeToString(), ::putMapping)
            }
            namesCsvBytes?.let { bytes ->
                parseDelimitedMappings(bytes.decodeToString(), ::putMapping)
            }
            namesJsonBytes?.let { bytes ->
                val text = bytes.decodeToString().trim()
                if (text.startsWith("{")) {
                    runCatching {
                        val obj = JSONObject(text)
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val value = obj.optString(key, "")
                            if (value.isNotBlank()) {
                                putMapping(key, value)
                            }
                        }
                    }
                } else if (text.startsWith("[")) {
                    runCatching {
                        val arr = JSONArray(text)
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val file = item.optString("file").ifBlank {
                                item.optString("filename").ifBlank { item.optString("image") }
                            }
                            val name = item.optString("name").ifBlank { item.optString("title") }
                            if (file.isNotBlank() && name.isNotBlank()) {
                                putMapping(file, name)
                            }
                        }
                    }
                }
            }
            return result
        }

        private fun parseDelimitedMappings(
            text: String,
            onPair: (String, String) -> Unit,
        ) {
            text.lineSequence().forEachIndexed { index, rawLine ->
                val line = rawLine.trim()
                if (line.isBlank() || line.startsWith("#")) return@forEachIndexed
                val separator = when {
                    ',' in line -> ','
                    ';' in line -> ';'
                    '=' in line -> '='
                    ':' in line -> ':'
                    '\t' in line -> '\t'
                    else -> null
                } ?: return@forEachIndexed
                val idx = line.indexOf(separator)
                val key = line.substring(0, idx).trim().trim('"', '\'')
                val value = line.substring(idx + 1).trim().trim('"', '\'')
                if (index == 0 &&
                    key.lowercase(Locale.ROOT) in setOf("file", "filename", "image") &&
                    value.lowercase(Locale.ROOT) in setOf("name", "character", "title")
                ) {
                    return@forEachIndexed
                }
                onPair(key, value)
            }
        }

        internal fun resolveCharacterName(
            relativePath: String,
            overrides: Map<String, String>,
        ): String {
            val normPath = relativePath.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
            val baseName = normPath.substringAfterLast('/')
            val stemLower = baseName.substringBeforeLast('.', baseName)

            val matched = overrides[normPath] ?: overrides[baseName] ?: overrides[stemLower]
            if (!matched.isNullOrBlank()) {
                return matched.trim().take(16)
            }

            val rawBaseName = relativePath.replace('\\', '/').substringAfterLast('/')
            val rawStem = rawBaseName.substringBeforeLast('.', rawBaseName)
            val cleaned = cleanWordsAndTitleCase(rawStem).take(16).trim()
            return cleaned.ifBlank { "Character" }
        }

        private fun cleanWordsAndTitleCase(raw: String): String {
            return raw
                .replace('-', ' ')
                .replace('_', ' ')
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                    }
                }
        }
    }
}
