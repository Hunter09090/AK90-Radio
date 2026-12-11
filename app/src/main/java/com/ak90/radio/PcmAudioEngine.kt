package com.ak90.radio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean

/** PCM16 mono voice engine: 16 kHz, 20 ms frames. */
class PcmAudioEngine {
    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val FRAME_BYTES = 640
    }

    @Volatile var onFrame: ((ByteArray) -> Unit)? = null
    private val transmitting = AtomicBoolean(false)
    private val outputLock = Any()
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var track: AudioTrack? = null

    @Synchronized
    fun startTransmit() {
        if (!transmitting.compareAndSet(false, true)) return
        try {
            val minIn = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            require(minIn > 0) { "Microphone audio format is not supported" }
            val input = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minIn, FRAME_BYTES * 4)
            )
            check(input.state == AudioRecord.STATE_INITIALIZED) { "Could not initialize microphone" }
            recorder = input
            input.startRecording()
            Thread {
                val frame = ByteArray(FRAME_BYTES)
                try {
                    while (transmitting.get()) {
                        var offset = 0
                        while (offset < FRAME_BYTES && transmitting.get()) {
                            val count = input.read(frame, offset, FRAME_BYTES - offset)
                            if (count > 0) offset += count
                            else if (count < 0) break
                        }
                        if (offset == FRAME_BYTES && transmitting.get()) onFrame?.invoke(frame.copyOf())
                        else if (offset == 0) break
                    }
                } finally {
                    stopTransmit()
                }
            }.apply { name = "AK90-AudioCapture"; start() }
        } catch (e: Exception) {
            stopTransmit()
            throw e
        }
    }

    fun playFrame(frame: ByteArray) {
        if (frame.isEmpty()) return
        try {
            val output = synchronized(outputLock) { track ?: createOutputTrack().also { track = it } }
            val fixedFrame = if (frame.size == FRAME_BYTES) frame else frame.copyOf(FRAME_BYTES)
            output.write(fixedFrame, 0, fixedFrame.size, AudioTrack.WRITE_BLOCKING)
        } catch (_: Exception) { }
    }

    private fun createOutputTrack(): AudioTrack {
        val minOut = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        require(minOut > 0) { "Speaker audio format is not supported" }
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minOut, FRAME_BYTES * 8))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also {
                check(it.state == AudioTrack.STATE_INITIALIZED) { "Could not initialize speaker" }
                it.play()
            }
    }

    @Synchronized
    fun stopTransmit() {
        transmitting.set(false)
        val input = recorder
        recorder = null
        try { input?.stop() } catch (_: Exception) {}
        try { input?.release() } catch (_: Exception) {}
    }

    fun release() {
        stopTransmit()
        synchronized(outputLock) {
            val output = track
            track = null
            try { output?.pause() } catch (_: Exception) {}
            try { output?.flush() } catch (_: Exception) {}
            try { output?.release() } catch (_: Exception) {}
        }
    }
}