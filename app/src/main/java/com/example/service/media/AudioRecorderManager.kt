package com.example.service.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class AudioRecorderManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentFile: File? = null
    private var startMillis: Long = 0L

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _playingUri = MutableStateFlow<String?>(null)
    val playingUri: StateFlow<String?> = _playingUri.asStateFlow()

    fun startRecording(fileNamePrefix: String = "jarvis_rec"): Result<File> {
        stopRecording()
        stopPlaying()
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "${fileNamePrefix}_${System.currentTimeMillis()}.m4a")
        return try {
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            currentFile = file
            startMillis = System.currentTimeMillis()
            _isRecording.value = true
            Result.success(file)
        } catch (e: Exception) {
            runCatching { file.delete() }
            _isRecording.value = false
            Result.failure(Exception("خطا در شروع ضبط صدا: ${e.localizedMessage}"))
        }
    }

    fun stopRecording(): Pair<File?, Long> {
        val dur = if (startMillis > 0L) System.currentTimeMillis() - startMillis else 0L
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        _isRecording.value = false
        val f = currentFile
        currentFile = null
        startMillis = 0L
        return f to dur
    }

    fun playFile(pathOrUri: String, onError: (String) -> Unit = {}) {
        stopPlaying()
        try {
            val mp = MediaPlayer().apply {
                if (pathOrUri.startsWith("content://")) {
                    setDataSource(context, android.net.Uri.parse(pathOrUri))
                } else {
                    setDataSource(pathOrUri)
                }
                setOnCompletionListener {
                    _playingUri.value = null
                    runCatching { it.release() }
                    if (player === it) player = null
                }
                prepare()
                start()
            }
            player = mp
            _playingUri.value = pathOrUri
        } catch (e: Exception) {
            _playingUri.value = null
            onError("امکان پخش فایل وجود ندارد: ${e.localizedMessage}")
        }
    }

    fun stopPlaying() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _playingUri.value = null
    }
}
