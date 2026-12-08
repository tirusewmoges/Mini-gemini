package com.example.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "GeminiAudioPlayer"
private const val SAMPLE_RATE_HZ = 24_000
private const val WAV_HEADER_SIZE = 44

/**
 * Streams and caches Gemini Studio TTS PCM audio (24 kHz, 16-bit signed LE mono)
 * directly through AudioTrack—completely replacing the robotic device TTS engine.
 */
class GeminiAudioPlayer {

    private val pcmCache = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size.coerceAtLeast(1)
    }

    private val sessionCounter = AtomicLong(0L)
    private val trackLock = Any()

    @Volatile
    private var activeTrack: AudioTrack? = null

    fun cacheKey(text: String, voice: AiVoice): String {
        return "${voice.voiceId}:${text.trim().hashCode()}:${text.length}"
    }

    suspend fun playStreamedSpeech(
        cacheKey: String,
        speed: SpeechSpeed,
        audioChunks: Flow<ByteArray>,
        onFirstAudioChunk: () -> Unit
    ) {
        val mySession = sessionCounter.incrementAndGet()
        stopInternal()

        val cached = synchronized(pcmCache) { pcmCache.get(cacheKey) }
        if (cached != null && cached.isNotEmpty()) {
            onFirstAudioChunk()
            playPcmBuffer(mySession, cached, speed)
            return
        }

        val collectedPcm = ByteArrayOutputStream()
        var track: AudioTrack? = null
        var firstChunk = true

        try {
            withContext(Dispatchers.IO) {
                audioChunks.collect { rawChunk ->
                    if (sessionCounter.get() != mySession) return@collect
                    val pcm = if (firstChunk) {
                        firstChunk = false
                        onFirstAudioChunk()
                        stripOptionalWavHeader(rawChunk)
                    } else {
                        rawChunk
                    }
                    if (pcm.isEmpty()) return@collect
                    collectedPcm.write(pcm)

                    val player = track ?: createAudioTrack(speed).also { created ->
                        synchronized(trackLock) {
                            if (sessionCounter.get() != mySession) {
                                runCatching { created.release() }
                                return@collect
                            }
                            activeTrack = created
                        }
                        created.play()
                        track = created
                    }

                    writeAllPcm(player, pcm, mySession)
                }

                val finalTrack = track
                if (finalTrack != null && sessionCounter.get() == mySession) {
                    val bytes = collectedPcm.toByteArray()
                    if (bytes.isNotEmpty() && bytes.size <= 4 * 1024 * 1024) {
                        synchronized(pcmCache) { pcmCache.put(cacheKey, bytes) }
                    }
                    // Allow remaining buffered frames to drain naturally
                    val estimatedTailMs = ((bytes.size.toLong() * 1000L) / (SAMPLE_RATE_HZ * 2L))
                        .coerceIn(250L, 1200L)
                    kotlinx.coroutines.delay(estimatedTailMs.coerceAtMost(450L))
                }
            }
        } finally {
            track?.let { current ->
                synchronized(trackLock) {
                    if (activeTrack === current) {
                        activeTrack = null
                    }
                }
                runCatching {
                    if (current.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        current.stop()
                    }
                }
                runCatching { current.release() }
            }
        }
    }

    private suspend fun playPcmBuffer(
        mySession: Long,
        pcm: ByteArray,
        speed: SpeechSpeed
    ) {
        withContext(Dispatchers.IO) {
            val player = createAudioTrack(speed)
            synchronized(trackLock) {
                if (sessionCounter.get() != mySession) {
                    runCatching { player.release() }
                    return@withContext
                }
                activeTrack = player
            }
            try {
                player.play()
                var offset = 0
                val step = 4096
                while (offset < pcm.size && sessionCounter.get() == mySession) {
                    val count = minOf(step, pcm.size - offset)
                    val written = player.write(pcm, offset, count, AudioTrack.WRITE_BLOCKING)
                    if (written <= 0) break
                    offset += written
                }
            } finally {
                synchronized(trackLock) {
                    if (activeTrack === player) {
                        activeTrack = null
                    }
                }
                runCatching {
                    if (player.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        player.stop()
                    }
                }
                runCatching { player.release() }
            }
        }
    }

    private fun writeAllPcm(player: AudioTrack, pcm: ByteArray, mySession: Long) {
        var offset = 0
        while (offset < pcm.size && sessionCounter.get() == mySession) {
            val written = player.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_BLOCKING)
            if (written <= 0) break
            offset += written
        }
    }

    private fun createAudioTrack(speed: SpeechSpeed): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)
        val bufferSize = minBuf * 2

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE_HZ)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (speed.rate != 1.0f) {
            runCatching {
                track.playbackParams = PlaybackParams().setSpeed(speed.rate)
            }.onFailure { err ->
                Log.w(TAG, "Playback speed ignored by device mixer: ${err.message}")
            }
        }
        return track
    }

    private fun stripOptionalWavHeader(bytes: ByteArray): ByteArray {
        if (bytes.size > WAV_HEADER_SIZE &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            return bytes.copyOfRange(WAV_HEADER_SIZE, bytes.size)
        }
        return bytes
    }

    fun stop() {
        sessionCounter.incrementAndGet()
        stopInternal()
    }

    private fun stopInternal() {
        val current = synchronized(trackLock) {
            activeTrack.also { activeTrack = null }
        }
        current?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    fun release() {
        stop()
        synchronized(pcmCache) { pcmCache.evictAll() }
    }
}
