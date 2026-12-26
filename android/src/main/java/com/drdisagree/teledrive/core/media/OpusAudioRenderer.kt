package com.drdisagree.teledrive.core.media

import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.DecoderException
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.DecoderOutputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.SimpleDecoderOutputBuffer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.DecoderAudioRenderer
import io.github.jaredmdobson.concentus.OpusDecoder as ConcentusDecoder
import io.github.jaredmdobson.concentus.OpusException
import java.nio.ByteOrder

/**
 * Software Opus decoder for voice notes.
 *
 * Telegram voice notes are Ogg Opus. Many devices ship no platform Opus
 * MediaCodec, so ExoPlayer fails with a decoder error even though the
 * container parses fine. This renderer decodes Opus in pure Java
 * (Concentus, BSD-licensed port of libopus) and is registered ahead of the
 * platform audio renderer, so Opus always plays.
 */
@OptIn(UnstableApi::class)
class OpusAudioRenderer(
    eventHandler: Handler? = null,
    eventListener: AudioRendererEventListener? = null,
    audioSink: androidx.media3.exoplayer.audio.AudioSink? = null
) : DecoderAudioRenderer<OpusAudioRenderer.Decoder>(
    eventHandler,
    eventListener,
    audioSink ?: androidx.media3.exoplayer.audio.DefaultAudioSink.Builder().build()
) {

    override fun supportsFormatInternal(format: Format): Int =
        if (format.sampleMimeType == MimeTypes.AUDIO_OPUS) {
            C.FORMAT_HANDLED
        } else {
            C.FORMAT_UNSUPPORTED_SUBTYPE
        }

    override fun createDecoder(
        format: Format,
        cryptoConfig: CryptoConfig?
    ): Decoder = Decoder(format)

    override fun getOutputFormat(decoder: Decoder): Format = decoder.outputFormat

    override fun getName(): String = "ConcentusOpusAudioRenderer"

    class Decoder(format: Format) :
        SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, DecoderException>(
            @Suppress("UNCHECKED_CAST")
            (arrayOfNulls<DecoderInputBuffer>(INPUT_BUFFERS) as Array<DecoderInputBuffer>),
            @Suppress("UNCHECKED_CAST")
            (arrayOfNulls<SimpleDecoderOutputBuffer>(OUTPUT_BUFFERS)
                as Array<SimpleDecoderOutputBuffer>)
        ), DecoderOutputBuffer.Owner<SimpleDecoderOutputBuffer> {

        override fun releaseOutputBuffer(outputBuffer: SimpleDecoderOutputBuffer) {
            super.releaseOutputBuffer(outputBuffer)
        }

        private val channelCount: Int = when {
            format.channelCount in 1..2 -> format.channelCount
            else -> opusHeadChannelCount(format) ?: 1
        }

        val outputFormat: Format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setChannelCount(channelCount)
            .setSampleRate(SAMPLE_RATE)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .build()

        private var decoder = ConcentusDecoder(SAMPLE_RATE, channelCount)
        private val pcm = ShortArray(MAX_FRAME_SAMPLES * channelCount)

        init {
            setInitialInputBufferSize(INPUT_BUFFER_SIZE)
        }

        override fun createInputBuffer(): DecoderInputBuffer =
            DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)

        override fun createOutputBuffer(): SimpleDecoderOutputBuffer =
            SimpleDecoderOutputBuffer(this)

        override fun createUnexpectedDecodeException(error: Throwable): DecoderException =
            DecoderException("Unexpected Opus decode error", error)

        override fun decode(
            inputBuffer: DecoderInputBuffer,
            outputBuffer: SimpleDecoderOutputBuffer,
            reset: Boolean
        ): DecoderException? {
            if (reset) decoder = ConcentusDecoder(SAMPLE_RATE, channelCount)

            val data = inputBuffer.data ?: return null
            val packet = ByteArray(data.remaining())
            data.get(packet)

            val samplesPerChannel = try {
                decoder.decode(
                    packet, 0, packet.size,
                    pcm, 0, MAX_FRAME_SAMPLES,
                    /* decodeFec = */ false
                )
            } catch (e: OpusException) {
                return DecoderException("Opus decode failed", e)
            }
            if (samplesPerChannel < 0) {
                return DecoderException("Opus decode failed: $samplesPerChannel")
            }

            val byteCount = samplesPerChannel * channelCount * 2
            val out = outputBuffer.init(inputBuffer.timeUs, byteCount)
                .order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until samplesPerChannel * channelCount) {
                out.putShort(pcm[i])
            }
            out.flip()

            if (!isAtLeastOutputStartTimeUs(inputBuffer.timeUs)) {
                outputBuffer.addFlag(C.BUFFER_FLAG_DECODE_ONLY)
            }
            return null
        }

        override fun getName(): String = "ConcentusOpusDecoder"

        private fun opusHeadChannelCount(format: Format): Int? {
            val head = format.initializationData.firstOrNull() ?: return null
            // OpusHead: "OpusHead" (8) + version (1) + channel count (1).
            if (head.size < 10) return null
            val magic = String(head, 0, 8, Charsets.US_ASCII)
            if (magic != "OpusHead") return null
            return (head[9].toInt() and 0xFF).takeIf { it in 1..2 }
        }

        private companion object {
            const val SAMPLE_RATE = 48_000
            const val MAX_FRAME_SAMPLES = 5_760 // 120 ms at 48 kHz
            const val INPUT_BUFFERS = 16
            const val OUTPUT_BUFFERS = 16
            const val INPUT_BUFFER_SIZE = 8 * 1024
        }
    }
}
