package com.example.service.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Base64
import com.example.data.remote.GeminiApiClient
import com.example.data.remote.GeminiInlinePart
import com.example.data.remote.GeminiRequestTurn
import com.example.domain.AppLanguage
import com.example.domain.DubbingStage
import com.example.domain.SubtitleCue
import com.example.service.voice.JarvisVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

data class DubbingResult(
    val extractedAudioFile: File,
    val detectedSourceLang: String,
    val cues: List<SubtitleCue>,
    val srtFile: File,
    val dubbedAudioFile: File?,
    val exportedVideoFile: File?
)

/**
 * Genuine Android Video Dubbing & Translation Pipeline:
 * 1. Extract audio track from video using MediaExtractor + MediaMuxer
 * 2. Transcribe + Detect Language + Translate with timestamps via Gemini Multimodal Audio API
 * 3. Generate editable SRT subtitles
 * 4. Synthesize TTS WAV audio for each cue via JarvisVoiceEngine
 * 5. Mix PCM timeline & encode AAC via MediaCodec + mux with original video track via MediaMuxer into MP4
 */
class VideoDubbingEngine(
    private val context: Context,
    private val geminiClient: GeminiApiClient,
    private val voiceEngine: JarvisVoiceEngine
) {

    suspend fun extractAudioFromVideo(
        videoUri: Uri,
        onProgress: (DubbingStage, Int) -> Unit
    ): Result<Pair<File, Long>> = withContext(Dispatchers.IO) {
        onProgress(DubbingStage.EXTRACTING_AUDIO, 15)
        val outDir = File(context.filesDir, "dubbing").apply { mkdirs() }
        val audioFile = File(outDir, "extracted_${System.currentTimeMillis()}.m4a")

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, videoUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                return@withContext Result.failure(Exception("این ویدیو فاقد ترک صوتی قابل استخراج است."))
            }

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(audioFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()
            while (true) {
                coroutineContext.ensureActive()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                extractor.advance()
            }

            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()

            Result.success(audioFile to durationMs)
        } catch (ce: CancellationException) {
            runCatching { audioFile.delete() }
            throw ce
        } catch (e: Exception) {
            runCatching { audioFile.delete() }
            Result.failure(Exception("خطا در استخراج صدا از ویدیو: ${e.localizedMessage}"))
        } finally {
            runCatching { muxer?.stop(); muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    suspend fun transcribeAndTranslateAudio(
        audioFile: File,
        apiKey: String,
        model: String,
        targetLang: AppLanguage,
        onProgress: (DubbingStage, Int) -> Unit
    ): Result<Pair<String, List<SubtitleCue>>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("برای پیاده‌سازی گفتار و ترجمه خودکار ویدیو، کلید Gemini API الزامی است.")
            )
        }
        val sizeBytes = audioFile.length()
        if (sizeBytes > 16 * 1024 * 1024) {
            return@withContext Result.failure(
                IllegalArgumentException("حجم صوت استخراج‌شده بیش از ۱۶ مگابایت است؛ لطفاً ویدیوی کوتاه‌تری انتخاب کنید.")
            )
        }

        onProgress(DubbingStage.TRANSCRIBING, 38)
        val b64 = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
        val targetName = if (targetLang == AppLanguage.FA) "Persian (Farsi)" else "English"

        val prompt = """
            Listen carefully to the attached audio track.
            1. Detect the spoken source language.
            2. Transcribe all spoken segments with accurate start_ms and end_ms timestamps.
            3. Translate each segment naturally into $targetName for video dubbing (keep phrasing concise so it fits the segment duration).
            Return ONLY valid JSON without markdown fences in this exact schema:
            {"detectedLanguage":"en","segments":[{"startMs":0,"endMs":3200,"original":"...","translated":"..."}]}
        """.trimIndent()

        val resp = geminiClient.generateOnce(
            apiKey = apiKey,
            model = model,
            systemPrompt = "You are a precise multimedia transcription and dubbing subtitle engine.",
            turns = listOf(
                GeminiRequestTurn(
                    role = "user",
                    text = prompt,
                    inlineParts = listOf(GeminiInlinePart("audio/mp4", b64))
                )
            )
        )

        resp.fold(
            onSuccess = { (rawText, _) ->
                onProgress(DubbingStage.TRANSLATING, 55)
                try {
                    val jsonStr = rawText
                        .removePrefix("```json")
                        .removePrefix("```")
                        .removeSuffix("```")
                        .trim()
                    val startIdx = jsonStr.indexOf('{')
                    val endIdx = jsonStr.lastIndexOf('}')
                    val cleanJson = if (startIdx >= 0 && endIdx > startIdx) jsonStr.substring(startIdx, endIdx + 1) else jsonStr
                    val obj = JSONObject(cleanJson)
                    val detected = obj.optString("detectedLanguage", "auto")
                    val arr = obj.optJSONArray("segments") ?: JSONArray()
                    val cues = mutableListOf<SubtitleCue>()
                    for (i in 0 until arr.length()) {
                        val s = arr.getJSONObject(i)
                        cues.add(
                            SubtitleCue(
                                index = i + 1,
                                startMs = s.optLong("startMs", i * 3000L),
                                endMs = s.optLong("endMs", (i + 1) * 3000L),
                                originalText = s.optString("original"),
                                translatedText = s.optString("translated")
                            )
                        )
                    }
                    if (cues.isEmpty()) {
                        Result.failure(Exception("گفتاری در فایل صوتی تشخیص داده نشد."))
                    } else {
                        Result.success(detected to cues)
                    }
                } catch (e: Exception) {
                    Result.failure(Exception("خطا در تفسیر خروجی زیرنویس: ${e.localizedMessage}"))
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun synthesizeMixAndExportVideo(
        sourceVideoUri: Uri,
        cues: List<SubtitleCue>,
        targetLang: AppLanguage,
        totalDurationMs: Long,
        onProgress: (DubbingStage, Int) -> Unit
    ): Result<Triple<File, File, File>> = withContext(Dispatchers.IO) {
        if (cues.isEmpty()) return@withContext Result.failure(IllegalArgumentException("زیرنویسی برای دوبله وجود ندارد."))
        val outDir = File(context.filesDir, "dubbing_exports").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val srtFile = File(outDir, "subtitles_$stamp.srt")
        val mixedWavFile = File(outDir, "dubbed_audio_$stamp.wav")
        val aacFile = File(outDir, "dubbed_audio_$stamp.aac")
        val finalMp4 = File(outDir, "jarvis_dubbed_$stamp.mp4")

        try {
            // Write real .srt file
            srtFile.writeText(buildSrtContent(cues), Charsets.UTF_8)

            // Synthesize each cue to WAV
            onProgress(DubbingStage.SYNTHESIZING_VOICE, 68)
            val cueWavFiles = mutableListOf<Pair<SubtitleCue, File>>()
            cues.forEachIndexed { idx, cue ->
                coroutineContext.ensureActive()
                val segFile = File(context.cacheDir, "tts_cue_${stamp}_$idx.wav")
                val ok = voiceEngine.synthesizeToWavFile(cue.translatedText, segFile, targetLang)
                if (ok) cueWavFiles.add(cue to segFile)
            }
            if (cueWavFiles.isEmpty()) {
                return@withContext Result.failure(
                    Exception("تولید صوت دوبله با موتور TTS دستگاه انجام نشد. مطمئن شوید صدای فارسی/انگلیسی در TTS نصب است.")
                )
            }

            // Mix WAV segments onto timeline at 16kHz mono 16-bit PCM
            onProgress(DubbingStage.MIXING_AND_EXPORTING, 80)
            val effectiveDuration = maxOf(totalDurationMs, (cues.maxOfOrNull { it.endMs } ?: 5000L) + 1000L)
            mixWavTimeline(cueWavFiles, mixedWavFile, effectiveDuration)
            cueWavFiles.forEach { runCatching { it.second.delete() } }

            // Encode WAV -> AAC ADTS/raw & mux with original video track
            encodeWavToAacAndMuxWithVideo(mixedWavFile, sourceVideoUri, aacFile, finalMp4)

            onProgress(DubbingStage.COMPLETED, 100)
            Result.success(Triple(srtFile, mixedWavFile, finalMp4))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(Exception("خطا در میکس و خروجی ویدیو: ${e.localizedMessage}"))
        }
    }

    private fun buildSrtContent(cues: List<SubtitleCue>): String {
        fun fmt(ms: Long): String {
            val h = ms / 3_600_000
            val m = (ms % 3_600_000) / 60_000
            val s = (ms % 60_000) / 1000
            val rem = ms % 1000
            return String.format("%02d:%02d:%02d,%03d", h, m, s, rem)
        }
        return cues.joinToString("\n\n") { cue ->
            "${cue.index}\n${fmt(cue.startMs)} --> ${fmt(cue.endMs)}\n${cue.translatedText}"
        }
    }

    private fun mixWavTimeline(
        segments: List<Pair<SubtitleCue, File>>,
        outWav: File,
        totalDurationMs: Long
    ) {
        val sampleRate = 22050
        val totalSamples = ((totalDurationMs / 1000.0) * sampleRate).toInt().coerceAtLeast(sampleRate)
        val mixBuffer = ShortArray(totalSamples)

        segments.forEach { (cue, wavFile) ->
            val parsed = readWavPcm16MonoResampled(wavFile, sampleRate) ?: return@forEach
            val startSample = ((cue.startMs / 1000.0) * sampleRate).toInt().coerceIn(0, totalSamples - 1)
            for (i in parsed.indices) {
                val dstIdx = startSample + i
                if (dstIdx >= totalSamples) break
                val sum = mixBuffer[dstIdx].toInt() + parsed[i].toInt()
                mixBuffer[dstIdx] = sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }

        FileOutputStream(outWav).use { fos ->
            val dataBytes = mixBuffer.size * 2
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + dataBytes)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1) // PCM
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(sampleRate * 2)
                putShort(2)
                putShort(16)
                put("data".toByteArray())
                putInt(dataBytes)
            }.array()
            fos.write(header)
            val pcmBytes = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
            mixBuffer.forEach { pcmBytes.putShort(it) }
            fos.write(pcmBytes.array())
        }
    }

    private fun readWavPcm16MonoResampled(file: File, targetRate: Int): ShortArray? {
        return try {
            val bytes = FileInputStream(file).use { it.readBytes() }
            if (bytes.size < 44) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val channels = bb.getShort(22).toInt().coerceAtLeast(1)
            val srcRate = bb.getInt(24).coerceAtLeast(8000)
            // Find "data" chunk
            var offset = 12
            var dataSize = 0
            while (offset + 8 < bytes.size) {
                val id = String(bytes, offset, 4, Charsets.US_ASCII)
                val chunkSize = bb.getInt(offset + 4)
                if (id == "data") {
                    offset += 8
                    dataSize = minOf(chunkSize, bytes.size - offset)
                    break
                }
                offset += 8 + chunkSize
            }
            if (dataSize <= 0) return null
            val srcFrames = dataSize / (2 * channels)
            val srcMono = ShortArray(srcFrames)
            for (f in 0 until srcFrames) {
                srcMono[f] = bb.getShort(offset + f * 2 * channels)
            }
            if (srcRate == targetRate) return srcMono
            val ratio = srcRate.toDouble() / targetRate.toDouble()
            val outLen = (srcFrames / ratio).toInt().coerceAtLeast(1)
            ShortArray(outLen) { i ->
                val srcIdx = (i * ratio).toInt().coerceIn(0, srcMono.lastIndex)
                srcMono[srcIdx]
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeWavToAacAndMuxWithVideo(
        wavFile: File,
        sourceVideoUri: Uri,
        tempAacMp4: File,
        finalMp4: File
    ) {
        val sampleRate = 22050
        val wavBytes = wavFile.readBytes()
        val pcmOffset = 44
        val pcmLen = (wavBytes.size - pcmOffset).coerceAtLeast(0)

        // 1) Encode PCM to AAC inside tempAacMp4
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()

        val tempMuxer = MediaMuxer(tempAacMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var aacTrack = -1
        var muxerStarted = false
        val info = MediaCodec.BufferInfo()
        var cursor = pcmOffset
        var totalSamplesFed = 0L
        var inputDone = false
        var outputDone = false

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (cursor >= pcmOffset + pcmLen) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val toCopy = minOf(inBuf.remaining(), pcmOffset + pcmLen - cursor)
                            inBuf.put(wavBytes, cursor, toCopy)
                            val ptsUs = (totalSamplesFed * 1_000_000L) / sampleRate
                            codec.queueInputBuffer(inIdx, 0, toCopy, ptsUs, 0)
                            cursor += toCopy
                            totalSamplesFed += (toCopy / 2)
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        aacTrack = tempMuxer.addTrack(codec.outputFormat)
                        tempMuxer.start()
                        muxerStarted = true
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)!!
                        if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            tempMuxer.writeSampleData(aacTrack, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop(); codec.release() }
            if (muxerStarted) runCatching { tempMuxer.stop() }
            runCatching { tempMuxer.release() }
        }

        // 2) Mux original video track + new dubbed AAC track into finalMp4
        val videoExt = MediaExtractor()
        val audioExt = MediaExtractor()
        val outMuxer = MediaMuxer(finalMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            videoExt.setDataSource(context, sourceVideoUri, null)
            var vidIdx = -1
            for (i in 0 until videoExt.trackCount) {
                val mime = videoExt.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    vidIdx = i
                    break
                }
            }
            if (vidIdx < 0) throw IllegalStateException("ترک ویدیویی یافت نشد.")
            videoExt.selectTrack(vidIdx)
            val outVidTrack = outMuxer.addTrack(videoExt.getTrackFormat(vidIdx))

            audioExt.setDataSource(tempAacMp4.absolutePath)
            var audIdx = -1
            for (i in 0 until audioExt.trackCount) {
                val mime = audioExt.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audIdx = i
                    break
                }
            }
            val outAudTrack = if (audIdx >= 0) {
                audioExt.selectTrack(audIdx)
                outMuxer.addTrack(audioExt.getTrackFormat(audIdx))
            } else -1

            outMuxer.start()
            val buf = ByteBuffer.allocate(512 * 1024)
            val bInfo = MediaCodec.BufferInfo()
            while (true) {
                val sz = videoExt.readSampleData(buf, 0)
                if (sz < 0) break
                bInfo.set(0, sz, videoExt.sampleTime, videoExt.sampleFlags)
                outMuxer.writeSampleData(outVidTrack, buf, bInfo)
                videoExt.advance()
            }
            if (outAudTrack >= 0) {
                while (true) {
                    val sz = audioExt.readSampleData(buf, 0)
                    if (sz < 0) break
                    bInfo.set(0, sz, audioExt.sampleTime, audioExt.sampleFlags)
                    outMuxer.writeSampleData(outAudTrack, buf, bInfo)
                    audioExt.advance()
                }
            }
        } finally {
            runCatching { outMuxer.stop(); outMuxer.release() }
            runCatching { videoExt.release() }
            runCatching { audioExt.release() }
            runCatching { tempAacMp4.delete() }
        }
    }
}
