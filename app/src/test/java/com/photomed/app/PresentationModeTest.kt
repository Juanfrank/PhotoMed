package com.photomed.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.photomed.app.ui.compare.PresentationMode
import com.photomed.app.ui.privacy.AppPrivacy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PresentationModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showsBeforeAfterAndAllowsCastingWhileOpen() {
        val a = Bitmap.createBitmap(30, 40, Bitmap.Config.ARGB_8888); val b = Bitmap.createBitmap(30, 40, Bitmap.Config.ARGB_8888)
        var open by mutableStateOf(true)
        compose.setContent { if (open) PresentationMode(listOf(a to "Antes · 1 ene", b to "Después · 1 mar")) { open = false } }
        compose.waitForIdle()
        assertTrue(AppPrivacy.allowCapture)
        compose.onNodeWithContentDescription("Antes y después: deslice para comparar").assertExists()
        compose.onNodeWithText("Antes · 1 ene").assertExists()
        open = false
        compose.waitForIdle()
        assertFalse(AppPrivacy.allowCapture)
    }
}
