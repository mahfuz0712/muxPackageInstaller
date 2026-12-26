package com.mux.packageinstaller.core

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BinaryManifestTest {
    private fun ByteArrayOutputStream.u16(v: Int) { write(v and 0xff); write(v shr 8 and 0xff) }
    private fun ByteArrayOutputStream.i32(v: Int) { u16(v and 0xffff); u16(v ushr 16) }
    private fun bytes(block: ByteArrayOutputStream.() -> Unit) = ByteArrayOutputStream().apply(block).toByteArray()

    private fun chunk(type: Int, header: Int, body: ByteArray) = bytes {
        u16(type); u16(header); i32(8 + body.size); write(body)
    }

    private fun pool(strings: List<String>): ByteArray {
        val data = ByteArrayOutputStream()
        val offsets = strings.map { s ->
            data.size().also {
                data.u16(s.length)
                data.write(s.toByteArray(Charsets.UTF_16LE))
                data.u16(0)
            }
        }
        return chunk(1, 28, bytes {
            i32(strings.size); i32(0); i32(0); i32(28 + 4 * strings.size); i32(0)
            offsets.forEach { i32(it) }
            write(data.toByteArray())
        })
    }

    /** attribute = name index, data type, value */
    private fun element(name: Int, vararg attributes: Triple<Int, Int, Int>) = chunk(0x0102, 16, bytes {
        i32(1); i32(-1)
        i32(-1); i32(name); u16(20); u16(20); u16(attributes.size); u16(0); u16(0); u16(0)
        attributes.forEach { (attr, type, value) ->
            i32(-1); i32(attr); i32(-1); u16(8); write(0); write(type); i32(value)
        }
    })

    @Test fun readsPackageAndMinSdk() {
        val strings = listOf("minSdkVersion", "manifest", "package", "com.example.app", "uses-sdk")
        val body = pool(strings) +
            element(1, Triple(2, 0x03, 3)) +
            element(4, Triple(0, 0x10, 35))
        val info = BinaryManifest.parse(chunk(3, 8, body))!!
        assertEquals("com.example.app", info.packageName)
        assertEquals(35, info.minSdk)
        assertNull(info.split)
    }

    @Test fun rejectsGarbage() {
        assertNull(BinaryManifest.parse(ByteArray(3)))
        assertNull(BinaryManifest.parse("<manifest/>".toByteArray()))
    }
}
