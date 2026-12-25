package io.github.burnout293.wallpapers.data

/** What a file really is, read from its first bytes: names and MIME types are often wrong. */
data class SniffedMedia(val kind: Kind, val extension: String)

object MediaSniffer {
    const val HEADER_SIZE = 512

    private val HEIF_BRANDS = setOf("heic", "heix", "heim", "heis", "hevc", "hevx", "mif1", "msf1")
    private val AVIF_BRANDS = setOf("avif", "avis")
    private val MP4_ATOMS = setOf("moov", "mdat", "wide", "free", "skip")

    fun sniff(head: ByteArray): SniffedMedia? {
        fun ascii(from: Int, length: Int): String =
            if (head.size < from + length) "" else String(head, from, length, Charsets.ISO_8859_1)

        fun starts(vararg bytes: Int): Boolean =
            head.size >= bytes.size && bytes.indices.all { head[it] == bytes[it].toByte() }

        return when {
            ascii(0, 4) == "GIF8" -> SniffedMedia(Kind.GIF, "gif")
            starts(0xFF, 0xD8, 0xFF) -> SniffedMedia(Kind.IMAGE, "jpg")
            starts(0x89, 0x50, 0x4E, 0x47) -> SniffedMedia(Kind.IMAGE, "png")
            ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP" -> SniffedMedia(Kind.IMAGE, "webp")
            ascii(0, 4) == "RIFF" && ascii(8, 4) == "AVI " -> SniffedMedia(Kind.VIDEO, "avi")
            ascii(4, 4) == "ftyp" -> when (ascii(8, 4)) {
                in HEIF_BRANDS -> SniffedMedia(Kind.IMAGE, "heic")
                in AVIF_BRANDS -> SniffedMedia(Kind.IMAGE, "avif")
                else -> SniffedMedia(Kind.VIDEO, "mp4")
            }
            ascii(4, 4) in MP4_ATOMS -> SniffedMedia(Kind.VIDEO, "mp4")
            starts(0x1A, 0x45, 0xDF, 0xA3) -> SniffedMedia(Kind.VIDEO, "mkv")
            starts(0x00, 0x00, 0x01, 0xBA) -> SniffedMedia(Kind.VIDEO, "mpg")
            ascii(0, 3) == "FLV" -> SniffedMedia(Kind.VIDEO, "flv")
            head.size > 188 && head[0] == TS_SYNC && head[188] == TS_SYNC -> SniffedMedia(Kind.VIDEO, "ts")
            else -> null
        }
    }

    fun looksLikeWebPage(head: ByteArray): Boolean {
        val text = String(head, Charsets.ISO_8859_1).trimStart('\uFEFF', 'ï', '»', '¿', ' ', '\n', '\r', '\t').lowercase()
        return text.startsWith("<!doctype html") || text.startsWith("<html") || text.startsWith("<head")
    }

    private const val TS_SYNC: Byte = 0x47
}
