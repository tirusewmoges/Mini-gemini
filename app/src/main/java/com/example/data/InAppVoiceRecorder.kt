package com.example.data

import android.content.Context
import android.media.MediaRecorder
import android.util.Log
import java.io.File

private const val TAG = "InAppVoiceRecorder"

class InAppVoiceRecorder {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    fun start(context: Context): Result<Unit> {
        return try {
            stopAndDiscard()
            val file = File(context.cacheDir, "voice_input_${System.currentTimeMillis()}.m4a")
            @Suppress("DEPRECATION")
            val mediaRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(64000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            outputFile = file
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start in-app voice recording", e)
            stopAndDiscard()
            Result.failure(e)
        }
    }

    fun readNormalizedAmplitude(): Float {
        return try {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 16000f).coerceIn(0.08f, 1f)
        } catch (_: Exception) {
            0.1f
        }
    }

    fun stopAndReadBytes(): ByteArray? {
        val file = outputFile
        try {
            recorder?.apply {
                stop()
                reset()
                release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Recorder stop error (recording may be too short)", e)
        } finally {
            recorder = null
        }

        val bytes = try {
            if (file != null && file.exists() && file.length() > 0L) {
                file.readBytes()
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading recorded voice bytes", e)
            null
        } finally {
            file?.delete()
            outputFile = null
        }
        return bytes
    }

    fun stopAndDiscard() {
        try {
            recorder?.apply {
                try {
                    stop()
                } catch (_: Exception) {
                }
                reset()
                release()
            }
        } catch (_: Exception) {
        } finally {
            recorder = null
            outputFile?.delete()
            outputFile = null
        }
    }
}
