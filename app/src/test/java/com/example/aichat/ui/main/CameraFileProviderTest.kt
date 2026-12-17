package com.example.aichat.ui.main

import android.content.ComponentName
import androidx.core.content.FileProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Regression test: FileProvider refuses to start when its manifest entry sets
 * grantUriPermissions to false, which crashed the app at launch.
 */
@RunWith(RobolectricTestRunner::class)
class CameraFileProviderTest {

    @Test
    fun fileProviderIsDeclaredWithUriPermissionGrants() {
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getProviderInfo(
            ComponentName(context, FileProvider::class.java),
            0,
        )

        assertTrue(info.grantUriPermissions)
        assertFalse(info.exported)
    }
}
