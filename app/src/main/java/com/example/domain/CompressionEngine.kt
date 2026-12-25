package com.example.domain

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

data class CompressionStats(
    val compressedBytes: ByteArray,
    val originalSize: Int,
    val compressedSize: Int
) {
    val savingsPercent: Double
        get() = if (originalSize <= 0) 0.0
        else ((originalSize - compressedSize).toDouble() / originalSize.toDouble()) * 100.0

    fun toBase64(): String = Base64.getEncoder().encodeToString(compressedBytes)

    fun summaryLabel(): String {
        val pct = "%.1f".format(savingsPercent)
        return "$originalSize B → $compressedSize B (-$pct%)"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompressionStats) return false
        return compressedBytes.contentEquals(other.compressedBytes) &&
            originalSize == other.originalSize &&
            compressedSize == other.compressedSize
    }

    override fun hashCode(): Int {
        var result = compressedBytes.contentHashCode()
        result = 31 * result + originalSize
        result = 31 * result + compressedSize
        return result
    }
}

/**
 * Lossless ZLIB DEFLATE compression engine powered purely by java.util.zip.
 * Zero external dependencies and bounded decompression to protect device memory.
 */
object CompressionEngine {
    private const val MAX_DECOMPRESSED_BYTES = 8 * 1024 * 1024 // 8 MB safety ceiling
    private const val CHUNK_SIZE = 4096

    fun compressText(text: String): CompressionStats {
        val input = text.toByteArray(Charsets.UTF_8)
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(maxOf(64, input.size / 2))
            val buffer = ByteArray(CHUNK_SIZE)
            while (!deflater.finished()) {
                val count = deflater.deflate(buffer)
                if (count == 0 && deflater.needsInput()) break
                out.write(buffer, 0, count)
            }
            val compressed = out.toByteArray()
            return CompressionStats(
                compressedBytes = compressed,
                originalSize = input.size,
                compressedSize = compressed.size
            )
        } finally {
            deflater.end()
        }
    }

    fun decompressToText(compressed: ByteArray): String {
        val inflater = Inflater()
        try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(CHUNK_SIZE)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    total += count
                    require(total <= MAX_DECOMPRESSED_BYTES) {
                        "Compressed payload exceeds $MAX_DECOMPRESSED_BYTES byte safety limit."
                    }
                    out.write(buffer, 0, count)
                }
            }
            return out.toByteArray().toString(Charsets.UTF_8)
        } finally {
            inflater.end()
        }
    }

    fun decompressBase64(encoded: String): String =
        decompressToText(Base64.getDecoder().decode(encoded.trim()))
}
