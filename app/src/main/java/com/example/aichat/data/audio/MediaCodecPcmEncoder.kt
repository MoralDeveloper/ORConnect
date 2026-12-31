package com.example.aichat.data.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteOrder
import kotlin.math.min

internal class MediaCodecPcmEncoder private constructor(
    private val codec: MediaCodec,
    private val muxer: MediaMuxer,
) : PcmEncoder {
    private var totalFrames = 0L
    private var trackIndex = -1
    private var muxerStarted = false

    override fun encode(samples: ShortArray, count: Int) {
        queue(samples, count)
    }

    override fun finish() {
        val inputIndex = dequeueInputBlocking()
        val endPtsUs = totalFrames * 1_000_000L / AudioRecorder.SAMPLE_RATE_HZ
        codec.queueInputBuffer(
            inputIndex,
            0,
            0,
            endPtsUs,
            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
        )
        drain(endOfStream = true)
        check(muxerStarted) { "The encoder produced no audio" }
        muxer.stop()
    }

    override fun release() {
        runCatching { codec.stop() }.exceptionOrNull()?.let {
            Log.w(TAG, "Could not stop the codec", it)
        }
        runCatching { codec.release() }.exceptionOrNull()?.let {
            Log.w(TAG, "Could not release the codec", it)
        }
        runCatching { muxer.release() }.exceptionOrNull()?.let {
            Log.w(TAG, "Could not release the muxer", it)
        }
    }

    private fun queue(pcm: ShortArray, count: Int) {
        var offset = 0
        var attempts = 0
        while (offset < count) {
            val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
            if (inputIndex >= 0) {
                attempts = 0
                val input = checkNotNull(codec.getInputBuffer(inputIndex)) {
                    "Encoder has no input buffer"
                }
                input.clear()
                input.order(ByteOrder.nativeOrder())
                val frames = min(input.remaining() / BYTES_PER_FRAME, count - offset)
                check(frames > 0) { "Encoder input buffer is too small" }
                for (i in 0 until frames) input.putShort(pcm[offset + i])
                val ptsUs = totalFrames * 1_000_000L / AudioRecorder.SAMPLE_RATE_HZ
                codec.queueInputBuffer(inputIndex, 0, frames * BYTES_PER_FRAME, ptsUs, 0)
                totalFrames += frames
                offset += frames
            } else {
                check(++attempts <= MAX_DRAIN_ATTEMPTS) { "Encoder did not accept audio" }
            }
            drain(endOfStream = false)
        }
    }

    private fun dequeueInputBlocking(): Int {
        repeat(MAX_DRAIN_ATTEMPTS) {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index >= 0) return index
            drain(endOfStream = false)
        }
        error("Encoder did not accept the end of the stream")
    }

    private fun drain(endOfStream: Boolean) {
        val info = MediaCodec.BufferInfo()
        var attempts = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) return
                check(++attempts <= MAX_DRAIN_ATTEMPTS) { "Encoder did not finish the stream" }
            } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                check(!muxerStarted) { "Encoder changed its output format twice" }
                trackIndex = muxer.addTrack(codec.outputFormat)
                muxer.start()
                muxerStarted = true
            } else if (index >= 0) {
                if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                    check(muxerStarted) { "Encoded audio arrived before the output format" }
                    val output = checkNotNull(codec.getOutputBuffer(index)) {
                        "Encoder has no output buffer"
                    }
                    output.position(info.offset)
                    output.limit(info.offset + info.size)
                    muxer.writeSampleData(trackIndex, output, info)
                }
                codec.releaseOutputBuffer(index, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
            }
        }
    }

    companion object {
        private const val TAG = "MediaCodecPcmEncoder"
        private const val BYTES_PER_FRAME = 2
        private const val MAX_INPUT_BYTES = 16 * 1024
        private const val TIMEOUT_US = 10_000L
        private const val MAX_DRAIN_ATTEMPTS = 100
        private const val AAC_BIT_RATE_BPS = 128_000

        fun aac(file: File): MediaCodecPcmEncoder? {
            var codec: MediaCodec? = null
            var muxer: MediaMuxer? = null
            try {
                val format = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    AudioRecorder.SAMPLE_RATE_HZ,
                    1,
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, AAC_BIT_RATE_BPS)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_INPUT_BYTES)
                }
                codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
                muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                return MediaCodecPcmEncoder(codec, muxer)
            } catch (e: Exception) {
                Log.w(TAG, "Could not start the AAC encoder", e)
                codec?.release()
                muxer?.release()
                return null
            }
        }
    }
}
