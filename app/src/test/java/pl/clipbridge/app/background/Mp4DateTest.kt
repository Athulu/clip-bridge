package pl.clipbridge.app.background

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer

class Mp4DateTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val time = 1_798_000_000_000L
    private val seconds = time / 1000 + 2_082_844_800L

    private fun bytes(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()

    private fun box(type: String, content: ByteArray, wide: Boolean = false) = bytes {
        writeInt(if (wide) 1 else content.size + 8)
        writeBytes(type)
        if (wide) writeLong(content.size + 16L)
        write(content)
    }

    private fun header(version: Int) = box(
        "mvhd",
        bytes {
            writeInt(version shl 24)
            repeat(2) { if (version == 1) writeLong(7) else writeInt(7) }
            write(ByteArray(80) { 9 })
        },
    )

    private fun file(content: ByteArray) = folder.newFile().apply { writeBytes(content) }

    @Test
    fun changesOnlyBothDates() {
        val before = box("ftyp", ByteArray(12)) + box("mdat", ByteArray(50), wide = true)
        val content = before + box("moov", box("udta", ByteArray(5)) + header(0))
        val file = file(content)
        assertTrue(setMp4Date(file, time))
        val dates = before.size + 8 + 13 + 12
        val expected = ByteBuffer.wrap(content.copyOf()).putInt(dates, seconds.toInt()).putInt(dates + 4, seconds.toInt()).array()
        assertArrayEquals(expected, file.readBytes())
    }

    @Test
    fun supportsLongDates() {
        val file = file(box("moov", header(1)))
        assertTrue(setMp4Date(file, time))
        assertEquals(seconds, ByteBuffer.wrap(file.readBytes()).getLong(8 + 12))
        assertEquals(seconds, ByteBuffer.wrap(file.readBytes()).getLong(8 + 20))
    }

    @Test
    fun leavesDamagedFilesAlone() {
        val damaged = listOf(
            ByteArray(0),
            "to nie jest film, tylko tekst".toByteArray(),
            box("ftyp", ByteArray(12)),
            box("moov", box("udta", ByteArray(5))),
            box("moov", header(0)).copyOf(30),
            bytes { writeInt(1); writeBytes("moov"); writeLong(-5) },
        )
        for (content in damaged) {
            val file = file(content)
            assertFalse(setMp4Date(file, time))
            assertArrayEquals(content, file.readBytes())
        }
    }
}
