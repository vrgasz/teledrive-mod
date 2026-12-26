package com.drdisagree.teledrive.core.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import io.github.jaredmdobson.concentus.OpusDecoder
import java.io.ByteArrayOutputStream
import java.io.EOFException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real container parsing on the JVM: a generated Ogg Opus voice note and an
 * H.264/AAC MP4 are fed through the same extractors the player selects, and
 * the extracted Opus packets are decoded with Concentus.
 */
@OptIn(UnstableApi::class)
class MediaExtractorTest {

    @Test
    fun voiceNoteExtractsAsOpusAndDecodes() {
        val bytes = resource("voice-note.ogg")
        val output = extract(bytes, "audio/ogg", "voice-20261226-210110-1.ogg")

        val formats = output.formats.values.flatten()
        assertEquals(listOf(MimeTypes.AUDIO_OPUS), formats.map { it.sampleMimeType })

        val packets = output.samples.values.flatten()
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
    fun videoExtractsAsAvcAndAac() {
        val bytes = resource("video-h264-aac.mp4")
        val output = extract(bytes, "video/mp4", "video-19922944.mp4")

        val mimeTypes = output.formats.values.flatten().map { it.sampleMimeType }.toSet()
        assertEquals(setOf(MimeTypes.VIDEO_H264, MimeTypes.AUDIO_AAC), mimeTypes)
        assertTrue(output.samples.values.flatten().isNotEmpty())
    }

    @Test
    fun unnamedForwardedVideoStillSelectsMp4Extractor() {
        // Index rows created before the naming fix have no extension; the
        // stored MIME type alone must be enough to pick the extractor.
        val bytes = resource("video-h264-aac.mp4")
        val output = extract(bytes, "video/mp4", "file-19922944")
        val mimeTypes = output.formats.values.flatten().map { it.sampleMimeType }.toSet()
        assertTrue(MimeTypes.VIDEO_H264 in mimeTypes)
    }

    private fun resource(name: String): ByteArray =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) { "missing $name" }
            .use { it.readBytes() }

    private fun extract(bytes: ByteArray, mimeType: String, fileName: String): CapturedOutput {
        val extractor: Extractor = MediaExtractors.factoryFor(mimeType, fileName)
            .createExtractors()
            .first()
        val output = CapturedOutput()
        extractor.init(output)
        val input = ByteArrayExtractorInput(bytes)
        val position = PositionHolder()
        var result = Extractor.RESULT_CONTINUE
        var guard = 0
        while (result == Extractor.RESULT_CONTINUE && guard++ < 10_000) {
            result = extractor.read(input, position)
            if (result == Extractor.RESULT_SEEK) {
                input.position = position.position.toInt()
            }
        }
        extractor.release()
        return output
    }

    private class CapturedOutput : ExtractorOutput {
        val formats = mutableMapOf<Int, MutableList<Format>>()
        val samples = mutableMapOf<Int, MutableList<ByteArray>>()

        override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
            private val pending = ByteArrayOutputStream()

            override fun format(format: Format) {
                formats.getOrPut(id) { mutableListOf() } += format
            }

            override fun sampleData(
                input: ExtractorInput,
                length: Int,
                allowEndOfInput: Boolean
            ): Int {
                val buffer = ByteArray(length)
                var read = 0
                while (read < length) {
                    val count = input.read(buffer, read, length - read)
                    if (count == C.RESULT_END_OF_INPUT) break
                    read += count
                }
                if (read == 0 && !allowEndOfInput) throw EOFException()
                pending.write(buffer, 0, read)
                return read
            }

            override fun sampleData(
                dataReader: androidx.media3.common.DataReader,
                length: Int,
                allowEndOfInput: Boolean
            ): Int {
                val buffer = ByteArray(length)
                var read = 0
                while (read < length) {
                    val count = dataReader.read(buffer, read, length - read)
                    if (count == C.RESULT_END_OF_INPUT) break
                    read += count
                }
                if (read == 0 && !allowEndOfInput) throw EOFException()
                pending.write(buffer, 0, read)
                return read
            }

            override fun sampleData(
                data: androidx.media3.common.util.ParsableByteArray,
                length: Int,
                sampleDataPart: Int
            ) {
                val bytes = ByteArray(length)
                data.readBytes(bytes, 0, length)
                pending.write(bytes)
            }

            override fun sampleMetadata(
                timeUs: Long,
                flags: Int,
                size: Int,
                offset: Int,
                cryptoData: TrackOutput.CryptoData?
            ) {
                val all = pending.toByteArray()
                val end = all.size - offset
                val start = end - size
                if (start >= 0 && end <= all.size) {
                    samples.getOrPut(id) { mutableListOf() } +=
                        all.copyOfRange(start, end)
                }
                pending.reset()
                if (offset > 0 && end >= 0) {
                    pending.write(all, end, offset)
                }
            }
        }

        override fun endTracks() = Unit

        override fun seekMap(seekMap: SeekMap) = Unit
    }

    private class ByteArrayExtractorInput(private val bytes: ByteArray) : ExtractorInput {
        var position: Int = 0

        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            if (position >= bytes.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, bytes.size - position)
            System.arraycopy(bytes, position, target, offset, count)
            position += count
            return count
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int) {
            if (!readFully(target, offset, length, false)) throw EOFException()
        }

        override fun readFully(
            target: ByteArray,
            offset: Int,
            length: Int,
            allowEndOfInput: Boolean
        ): Boolean {
            var read = 0
            while (read < length) {
                val count = read(target, offset + read, length - read)
                if (count == C.RESULT_END_OF_INPUT) {
                    if (allowEndOfInput) return false
                    throw EOFException()
                }
                read += count
            }
            return true
        }

        override fun skip(length: Int): Int {
            val count = minOf(length, bytes.size - position)
            position += count
            return count
        }

        override fun skipFully(length: Int) {
            if (!skipFully(length, false)) throw EOFException()
        }

        override fun skipFully(length: Int, allowEndOfInput: Boolean): Boolean {
            val skipped = skip(length)
            if (skipped < length) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            return true
        }

        override fun peek(target: ByteArray, offset: Int, length: Int): Int {
            if (position >= bytes.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, bytes.size - position)
            System.arraycopy(bytes, position, target, offset, count)
            return count
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int) {
            if (!peekFully(target, offset, length, false)) throw EOFException()
        }

        override fun peekFully(
            target: ByteArray,
            offset: Int,
            length: Int,
            allowEndOfInput: Boolean
        ): Boolean {
            if (position + length > bytes.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            System.arraycopy(bytes, position, target, offset, length)
            return true
        }

        override fun advancePeekPosition(length: Int) {
            if (!advancePeekPosition(length, false)) throw EOFException()
        }

        override fun advancePeekPosition(length: Int, allowEndOfInput: Boolean): Boolean {
            // Peeking is stateless here; extractors re-read from position.
            return position + length <= bytes.size || allowEndOfInput
        }

        override fun resetPeekPosition() = Unit

        override fun getPeekPosition(): Long = position.toLong()

        override fun getPosition(): Long = position.toLong()

        override fun getLength(): Long = bytes.size.toLong()

        override fun getUri(): android.net.Uri? = null

        override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()

        override fun <E : Throwable> setRetryPosition(position: Long, e: E) {
            throw e
        }
    }
}
