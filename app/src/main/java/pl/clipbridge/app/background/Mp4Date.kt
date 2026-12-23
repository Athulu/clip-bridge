package pl.clipbridge.app.background

import java.io.File
import java.io.RandomAccessFile

/** Sekundy między 1904 rokiem, od którego liczy MP4, a 1970. */
private const val EPOCH_OFFSET = 2_082_844_800L

/**
 * Wpisuje do MP4 datę utworzenia. Galeria sortuje według niej, a serwisy zostawiają tam datę publikacji,
 * więc bez tego nowo pobrany film trafiłby między stare. Zwraca false, gdy plik nie ma takiego pola.
 */
internal fun setMp4Date(file: File, timeMs: Long): Boolean = RandomAccessFile(file, "rw").use { mp4 ->
    val movie = mp4.findBox("moov", 0, mp4.length()) ?: return false
    val header = mp4.findBox("mvhd", movie.first, movie.last + 1) ?: return false
    if (header.last - header.first < 20) return false
    val seconds = timeMs / 1000 + EPOCH_OFFSET
    mp4.seek(header.first)
    val version = mp4.readInt() ushr 24
    // Za wersją i flagami są dwie daty: utworzenia i zmiany.
    repeat(2) { if (version == 1) mp4.writeLong(seconds) else mp4.writeInt(seconds.toInt()) }
    true
}

/** Zakres zawartości pierwszej części o nazwie [name] między [start] a [end]. */
private fun RandomAccessFile.findBox(name: String, start: Long, end: Long): LongRange? {
    var position = start
    while (position + 8 <= end) {
        seek(position)
        val shortSize = readInt().toLong() and 0xFFFFFFFFL
        val type = ByteArray(4).also(::readFully).toString(Charsets.ISO_8859_1)
        var headerSize = 8
        val size = when (shortSize) {
            0L -> end - position
            1L -> {
                if (position + 16 > end) return null
                headerSize = 16
                readLong()
            }
            else -> shortSize
        }
        if (size < headerSize || size > end - position) return null
        if (type == name) return position + headerSize until position + size
        position += size
    }
    return null
}
