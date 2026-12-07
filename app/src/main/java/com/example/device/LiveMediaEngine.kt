package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.sqrt

data class AudioChunkSnapshot(
    val encodedBase64: String,
    val normalizedLevel: Double,
)

object LiveMediaEngine {
    const val SAMPLE_RATE_HZ = 8000
    private const val CHUNK_SAMPLES = 5200 // ~650ms at 8 kHz

    fun hasCameraPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun encodeImageProxyToJpegBase64(imageProxy: ImageProxy, maxDimension: Int = 360, quality: Int = 50): String? {
        return runCatching {
            val rawBitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees
            val oriented = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                if (rotated != rawBitmap) rawBitmap.recycle()
                rotated
            } else {
                rawBitmap
            }

            val scale = minOf(
                maxDimension.toFloat() / oriented.width.coerceAtLeast(1),
                maxDimension.toFloat() / oriented.height.coerceAtLeast(1),
                1f
            )
            val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
            val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 0.99f) {
                val resized = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                if (resized != oriented) oriented.recycle()
                resized
            } else {
                oriented
            }

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            scaled.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun decodeJpegBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    fun createAudioRecorder(context: Context): AudioRecord? {
        if (!hasAudioPermission(context)) return null
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null
        val bufferSize = maxOf(minBuf * 2, CHUNK_SAMPLES * 2)
        return runCatching {
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (recorder.state == AudioRecord.STATE_INITIALIZED) recorder else {
                recorder.release()
                null
            }
        }.getOrNull()
    }

    fun readAudioChunk(recorder: AudioRecord): AudioChunkSnapshot? {
        val pcm = ShortArray(CHUNK_SAMPLES)
        var offset = 0
        while (offset < CHUNK_SAMPLES) {
            val read = recorder.read(pcm, offset, CHUNK_SAMPLES - offset)
            if (read <= 0) break
            offset += read
        }
        if (offset <= 0) return null

        var sumSq = 0.0
        val muLaw = ByteArray(offset)
        for (i in 0 until offset) {
            val s = pcm[i].toInt()
            sumSq += s.toDouble() * s.toDouble()
            muLaw[i] = linearToMuLaw(s)
        }
        val rms = sqrt(sumSq / offset) / 14000.0
        val level = rms.coerceIn(0.0, 1.0)
        return AudioChunkSnapshot(
            encodedBase64 = Base64.encodeToString(muLaw, Base64.NO_WRAP),
            normalizedLevel = level
        )
    }

    fun decodeMuLawBase64ToPcm16(base64: String): ShortArray? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            ShortArray(bytes.size) { i -> muLawToLinear(bytes[i]) }
        }.getOrNull()
    }

    // ITU-T G.711 mu-law compression (16-bit signed linear PCM -> 8-bit)
    private fun linearToMuLaw(sample: Int): Byte {
        val bias = 0x84
        val clip = 32635
        var sign = (sample shr 8) and 0x80
        var pcm = if (sign != 0) -sample else sample
        if (pcm > clip) pcm = clip
        pcm += bias
        var exponent = 7
        var mask = 0x4000
        while (exponent > 0 && (pcm and mask) == 0) {
            exponent--
            mask = mask shr 1
        }
        val mantissa = (pcm shr (exponent + 3)) and 0x0F
        val encoded = (sign or (exponent shl 4) or mantissa).inv()
        return encoded.toByte()
    }

    // ITU-T G.711 mu-law decompression (8-bit -> 16-bit signed linear PCM)
    private fun muLawToLinear(uVal: Byte): Short {
        val inv = uVal.toInt().inv() and 0xFF
        val sign = inv and 0x80
        val exponent = (inv shr 4) and 0x07
        val mantissa = inv and 0x0F
        var sample = ((mantissa shl 3) + 0x84) shl exponent
        sample -= 0x84
        val signed = if (sign != 0) -sample else sample
        return signed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}

class LiveAudioPlayer {
    private var track: AudioTrack? = null

    private fun ensureStarted(): AudioTrack? {
        track?.let { return it }
        val minBuf = AudioTrack.getMinBufferSize(
            LiveMediaEngine.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null
        return runCatching {
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(LiveMediaEngine.SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf * 3, 16384))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            audioTrack.play()
            track = audioTrack
            audioTrack
        }.getOrNull()
    }

    fun playBase64Chunk(audioBase64: String) {
        val pcm = LiveMediaEngine.decodeMuLawBase64ToPcm16(audioBase64) ?: return
        val audioTrack = ensureStarted() ?: return
        runCatching {
            audioTrack.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
        }
    }

    fun release() {
        runCatching {
            track?.pause()
            track?.flush()
            track?.stop()
            track?.release()
        }
        track = null
    }
}
