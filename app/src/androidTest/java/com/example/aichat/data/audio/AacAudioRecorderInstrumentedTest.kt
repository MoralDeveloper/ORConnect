package com.example.aichat.data.audio

import android.Manifest
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AacAudioRecorderInstrumentedTest {
    @get:Rule
    val permissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    @Test
    fun recordingProducesMonoAacInAnM4aContainer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "recorder-test").apply { mkdirs() }
        val file = File(directory, "recording.m4a")
        val recorder = AacAudioRecorder()
        var extractor: MediaExtractor? = null
        try {
            assertTrue(recorder.start(file))
            Thread.sleep(750)

            val duration = requireNotNull(recorder.stop())

            assertTrue(duration >= 500)
            assertTrue(file.length() > 0)
            extractor = MediaExtractor().apply { setDataSource(file.absolutePath) }
            assertEquals(1, extractor.trackCount)
            val format = extractor.getTrackFormat(0)
            assertEquals(MediaFormat.MIMETYPE_AUDIO_AAC, format.getString(MediaFormat.KEY_MIME))
            assertEquals(AudioRecorder.SAMPLE_RATE_HZ, format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
            assertEquals(1, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        } finally {
            recorder.release()
            extractor?.release()
            directory.deleteRecursively()
        }
    }
}
