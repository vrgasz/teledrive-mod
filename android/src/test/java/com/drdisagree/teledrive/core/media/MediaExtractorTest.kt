package com.drdisagree.teledrive.core.media

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import io.github.jaredmdobson.concentus.OpusDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Generated media fixtures: an Ogg Opus voice note and an H.264/AAC MP4.
 * The Opus packets are pulled out of the Ogg container and decoded with
 * Concentus, and extractor selection is checked for the MIME types the
 * index stores (including unnamed forwarded videos with no extension).
 */
@OptIn(UnstableApi::class)
class MediaExtractorTest {

    @Test
    fun voiceNotePacketsDecodeWithConcentus() {
        val packets = oggPackets(resource("voice-note.ogg"))
            .filterNot { it.startsWithAscii("OpusHead") || it.startsWithAscii("OpusTags") }
        assertTrue("expected Opus packets, got ${packets.size}", packets.size > 10)

        val decoder = OpusDecoder(48_000, 1)
        val pcm = ShortArray(5_760)
        var totalSamples = 0
        for (packet in packets) {
            val samples = decoder.decode(packet, 0, packet.size, pcm, 0, 5_760, false)
            assertTrue("Concentus failed on a packet: $samples", samples > 0)
            totalSamples += samples
        }
        // Two seconds of audio at 48 kHz, minus encoder delay/padding slack.
        assertTrue("decoded only $totalSamples samples", totalSamples > 48_000)
    }

    @Test
    fun videoFixtureIsH264WithAac() {
        val bytes = resource("video-h264-aac.mp4")
        assertTrue(bytes.containsAscii("ftyp"))
        assertTrue(bytes.containsAscii("avc1"))
        assertTrue(bytes.containsAscii("mp4a"))
    }

    @Test
    fun extractorSelectionUsesStoredMimeType() {
        assertEquals(
            "OggExtractor",
            extractorName("audio/ogg", "voice-20261226-210110-1.ogg")
        )
        assertEquals("Mp4Extractor", extractorName("video/mp4", "video-19922944.mp4"))
        // Index rows created before the naming fix have no extension; the
        // stored MIME type alone must be enough to pick the extractor.
        assertEquals("Mp4Extractor", extractorName("video/mp4", "file-19922944"))
        assertEquals("MatroskaExtractor", extractorName("video/x-matroska", "movie.mkv"))
    }

    private fun extractorName(mimeType: String, fileName: String): String =
        MediaExtractors.factoryFor(mimeType, fileName)
            .createExtractors()
            .first()
            .javaClass
            .simpleName

    private fun resource(name: String): ByteArray =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) { "missing $name" }
            .use { it.readBytes() }

    /** Minimal Ogg page parser: returns the logical packets in order. */
    private fun oggPackets(bytes: ByteArray): List<ByteArray> {
        val packets = mutableListOf<ByteArray>()
        var current = mutableListOf<Byte>()
        var offset = 0
        while (offset + 27 <= bytes.size) {
            check(bytes.copyOfRange(offset, offset + 4).startsWithAscii("OggS")) {
                "bad Ogg page at $offset"
            }
            val segmentCount = bytes[offset + 26].toInt() and 0xFF
            val segmentTable = offset + 27
            var dataOffset = segmentTable + segmentCount
            for (i in 0 until segmentCount) {
                val segmentSize = bytes[segmentTable + i].toInt() and 0xFF
                for (j in 0 until segmentSize) current += bytes[dataOffset + j]
                dataOffset += segmentSize
                if (segmentSize < 255) {
                    packets += current.toByteArray()
                    current = mutableListOf()
                }
            }
            offset = dataOffset
        }
        return packets
    }

    private fun ByteArray.startsWithAscii(prefix: String): Boolean =
        size >= prefix.length &&
            copyOfRange(0, prefix.length).decodeToString() == prefix

    private fun ByteArray.containsAscii(text: String): Boolean =
        String(this, Charsets.ISO_8859_1).contains(text)

    private fun List<Byte>.toByteArray(): ByteArray {
        val out = ByteArray(size)
        forEachIndexed { index, byte -> out[index] = byte }
        return out
    }
}
