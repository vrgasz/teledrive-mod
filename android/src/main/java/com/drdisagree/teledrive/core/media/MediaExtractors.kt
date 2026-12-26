package com.drdisagree.teledrive.core.media

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.ogg.OggExtractor
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.media3.extractor.wav.WavExtractor

/**
 * Streamed media is served from a synthetic telegram:// URI with no file
 * extension, so extractor sniffing has to guess the container from the first
 * bytes fetched over the Telegram data source. When the index already knows
 * the MIME type (or the file name), pick the extractor explicitly instead of
 * relying on sniffing, which can fail on partially downloaded prefixes.
 */
@OptIn(UnstableApi::class)
object MediaExtractors {

    fun factoryFor(mimeType: String?, fileName: String?): ExtractorsFactory {
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        val extension = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()

        return when {
            mime == "audio/ogg" || mime == "application/ogg" || mime == "audio/opus" ||
                extension == "ogg" || extension == "opus" || extension == "oga" ->
                ExtractorsFactory { arrayOf(OggExtractor()) }

            mime == "video/mp4" || mime == "audio/mp4" || mime == "video/quicktime" ||
                extension == "mp4" || extension == "m4a" || extension == "m4v" ||
                extension == "mov" ->
                ExtractorsFactory { arrayOf(Mp4Extractor(), FragmentedMp4Extractor()) }

            mime.contains("matroska") || mime == "video/webm" || mime == "audio/webm" ||
                extension == "mkv" || extension == "mka" || extension == "webm" ->
                ExtractorsFactory { arrayOf(MatroskaExtractor()) }

            mime == "audio/mpeg" || extension == "mp3" ->
                ExtractorsFactory { arrayOf(Mp3Extractor()) }

            mime == "audio/flac" || mime == "audio/x-flac" || extension == "flac" ->
                ExtractorsFactory { arrayOf(FlacExtractor()) }

            mime == "audio/wav" || mime == "audio/x-wav" || extension == "wav" ->
                ExtractorsFactory { arrayOf(WavExtractor()) }

            mime == "audio/aac" || mime == "audio/aacp" || extension == "aac" ->
                ExtractorsFactory { arrayOf(AdtsExtractor()) }

            else -> DefaultExtractorsFactory()
        }
    }
}
