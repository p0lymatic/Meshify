package com.polymatic.meshify.firmware

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val BLOCK_SIZE = 512
private const val FAMILY_FLAG = 0x2000
private const val NON_FIRMWARE_FLAGS = 0x1001
private val nrfFamilies = setOf(0xADA52840.toInt(), 0x621E937A)

internal object NrfUf2Flasher {
    suspend fun flash(resolver: ContentResolver, tree: Uri, image: File, onBytes: (Long) -> Unit) =
        withContext(Dispatchers.IO) {
            val chip = validate(image)
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId)
            val infoId = resolver.query(
                children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if ("INFO_UF2.TXT".equals(cursor.getString(0), ignoreCase = true)) return@use cursor.getString(1)
                }
                null
            } ?: error("INFO_UF2.TXT отсутствует · INFO_UF2.TXT missing")
            val info = DocumentsContract.buildDocumentUriUsingTree(tree, infoId)
            val metadata = checkNotNull(resolver.openInputStream(info)).use { input ->
                val bytes = ByteArray(4096)
                var length = 0
                while (length < bytes.size) {
                    val n = input.read(bytes, length, bytes.size - length)
                    if (n <= 0) break
                    length += n
                }
                String(bytes, 0, length, Charsets.UTF_8)
            }
            checkTarget(chip, metadata)

            val output = checkNotNull(DocumentsContract.createDocument(resolver, root, "application/octet-stream", "MESHCORE.UF2"))
            try {
                checkNotNull(resolver.openOutputStream(output, "w")).use { stream ->
                    image.inputStream().buffered().use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var written = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            stream.write(buffer, 0, count)
                            written += count
                            onBytes(written)
                        }
                    }
                }
            } catch (failure: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, output) }
                throw failure
            }
        }

    internal fun checkTarget(chip: String, metadata: String) {
        require("UF2" in metadata) { "Invalid INFO_UF2.TXT" }
        val model = Regex("""(?i)(?:nrf[- ]?)?528(?:40|33)""").find(metadata)?.value?.takeLast(5)
        require(model == null || chip.endsWith(model)) { "UF2: $chip ≠ nRF$model" }
    }

    internal fun validate(image: File): String {
        val size = image.length()
        require(size in BLOCK_SIZE.toLong()..MAX_UF2_BYTES.toLong() && size % BLOCK_SIZE == 0L) { "Invalid UF2 size" }
        val count = (size / BLOCK_SIZE).toInt()
        val ranges = java.util.TreeMap<Long, Long>()
        val seen = BooleanArray(count)
        val block = ByteBuffer.allocate(BLOCK_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        var familyId: Int? = null
        DataInputStream(image.inputStream().buffered()).use { input ->
            repeat(count) {
                input.readFully(block.array())
                require(block.getInt(0) == 0x0A324655 && block.getInt(4) == 0x9E5D5157.toInt() &&
                    block.getInt(508) == 0x0AB16F30) { "Invalid UF2 block" }
                val flags = block.getInt(8)
                val family = block.getInt(28)
                require(flags and FAMILY_FLAG != 0 && flags and NON_FIRMWARE_FLAGS == 0 &&
                    family in nrfFamilies && (familyId == null || familyId == family)) { "Expected an nRF52 firmware image" }
                familyId = family
                val address = block.getInt(12).toLong() and 0xFFFFFFFFL
                val payload = block.getInt(16)
                val flashSize = if (family == 0xADA52840.toInt()) 0x100000 else 0x80000
                require(address + payload <= flashSize) { "UF2 address outside nRF52 flash" }
                val number = block.getInt(20)
                require(payload in 1..476 && block.getInt(24) == count && number in seen.indices && !seen[number]) {
                    "Invalid UF2 block sequence"
                }
                val end = address + payload
                require((ranges.floorEntry(address)?.value ?: 0L) <= address &&
                    (ranges.ceilingKey(address) ?: Long.MAX_VALUE) >= end) { "Overlapping UF2 blocks" }
                ranges[address] = end
                seen[number] = true
            }
        }
        return if (familyId == 0xADA52840.toInt()) "nRF52840" else "nRF52833"
    }
}
