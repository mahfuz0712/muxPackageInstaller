package com.mux.packageinstaller.core

/**
 * Minimal reader for the compiled AndroidManifest.xml inside an APK.
 * The framework parser returns nothing for APKs that need a newer Android, so this
 * is how those are still identified and explained.
 */
data class ManifestInfo(
    val packageName: String?,
    val minSdk: Int?,
    val split: String?,
    val splitRequired: Boolean,
)

object BinaryManifest {
    private const val STRING_POOL = 0x0001
    private const val XML = 0x0003
    private const val RESOURCE_MAP = 0x0180
    private const val START_ELEMENT = 0x0102
    private const val TYPE_STRING = 0x03
    private const val ID_MIN_SDK = 0x0101020c
    private const val ID_SPLIT_REQUIRED = 0x01010591

    fun parse(bytes: ByteArray): ManifestInfo? = try {
        read(bytes)
    } catch (_: RuntimeException) {
        null // truncated or hostile input
    }

    private fun read(b: ByteArray): ManifestInfo? {
        if (u16(b, 0) != XML) return null
        var strings = emptyList<String>()
        var ids = IntArray(0)
        var packageName: String? = null
        var minSdk: Int? = null
        var split: String? = null
        var splitRequired = false

        var pos = u16(b, 2)
        while (pos + 8 <= b.size) {
            val type = u16(b, pos)
            val header = u16(b, pos + 2)
            val size = i32(b, pos + 4)
            if (size < 8 || size > b.size - pos) break
            when (type) {
                STRING_POOL -> strings = strings(b, pos, header)
                RESOURCE_MAP -> ids = IntArray((size - header) / 4) { i32(b, pos + header + it * 4) }
                START_ELEMENT -> {
                    val ext = pos + header
                    val element = strings.getOrNull(i32(b, ext + 4))
                    val start = u16(b, ext + 8)
                    val step = u16(b, ext + 10)
                    for (n in 0 until u16(b, ext + 12)) {
                        val a = ext + start + n * step
                        val nameIndex = i32(b, a + 4)
                        val name = strings.getOrNull(nameIndex)
                        val id = ids.getOrNull(nameIndex)
                        val dataType = b[a + 15].toInt() and 0xff
                        val data = i32(b, a + 16)
                        val text = if (dataType == TYPE_STRING) strings.getOrNull(data) else null
                        when {
                            element == "manifest" && name == "package" -> packageName = text
                            element == "manifest" && name == "split" -> split = text
                            element == "uses-sdk" && (id == ID_MIN_SDK || name == "minSdkVersion") ->
                                minSdk = if (dataType == TYPE_STRING) text?.toIntOrNull() else data
                            element == "application" && (id == ID_SPLIT_REQUIRED || name == "isSplitRequired") ->
                                splitRequired = data != 0
                        }
                    }
                }
            }
            pos += size
        }
        return ManifestInfo(packageName, minSdk, split, splitRequired)
    }

    private fun strings(b: ByteArray, pos: Int, header: Int): List<String> {
        val count = i32(b, pos + 8)
        require(count in 0..100_000)
        val utf8 = i32(b, pos + 16) and 0x100 != 0
        val data = pos + i32(b, pos + 20)
        return List(count) { index ->
            var p = data + i32(b, pos + header + index * 4)
            if (utf8) {
                // two lengths: characters, then bytes; each one or two bytes long
                p += if (b[p].toInt() and 0x80 != 0) 2 else 1
                var length = b[p].toInt() and 0xff
                p++
                if (length and 0x80 != 0) {
                    length = ((length and 0x7f) shl 8) or (b[p].toInt() and 0xff)
                    p++
                }
                String(b, p, length, Charsets.UTF_8)
            } else {
                var length = u16(b, p)
                p += 2
                if (length and 0x8000 != 0) {
                    length = ((length and 0x7fff) shl 16) or u16(b, p)
                    p += 2
                }
                String(b, p, length * 2, Charsets.UTF_16LE)
            }
        }
    }

    private fun u16(b: ByteArray, p: Int) = (b[p].toInt() and 0xff) or ((b[p + 1].toInt() and 0xff) shl 8)
    private fun i32(b: ByteArray, p: Int) = u16(b, p) or (u16(b, p + 2) shl 16)
}
