package com.toolex

import android.provider.DocumentsContract
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import java.util.regex.Pattern
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkspaceUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun navigateEditAndChangeTheme() {
        ui.onNodeWithText("Image Editor", substring = false).performClick()
        ui.onNodeWithText("Select Image").assertIsDisplayed()
        ui.onNodeWithText("Save", substring = false).assertDoesNotExist()
        ui.onNodeWithText("Create Color Background").performClick()
        ui.onNodeWithContentDescription("Background color 0").performClick()
        ui.waitUntil(30000) {
            ui.onAllNodesWithText("Save", substring = false).fetchSemanticsNodes().any { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Disabled) == null }
        }
        ui.onNodeWithText("Rotate", substring = false).performClick()
        ui.onNodeWithText("Rotate 90°").performClick()
        ui.onNodeWithText("Save", substring = false).performClick()
        ui.onNodeWithText("Export image").assertIsDisplayed()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Select Image").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("nav-2").performClick()
        ui.onNodeWithText("Appearance").performScrollTo().performClick()
        ui.onAllNodesWithText("System").onLast().performClick()
        ui.onNodeWithText("Dark").performClick()
        Assert.assertEquals(
            "Dark",
            ui.activity.getSharedPreferences("defaults", 0).getString("theme", ""),
        )
        ui.onAllNodesWithText("Dark").onLast().performClick()
        ui.onNodeWithText("Light").performClick()
        Assert.assertEquals(
            "Light",
            ui.activity.getSharedPreferences("defaults", 0).getString("theme", ""),
        )
    }

    @Test
    fun folderConsentAndTwoByteIdenticalExports() {
        Assume.assumeTrue(
            InstrumentationRegistry.getArguments().getString("toolexStorageE2e") == "true"
        )
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.executeShellCommand("mkdir -p /sdcard/Toolex")
        ui.onNodeWithTag("nav-2").performClick()
        ui.onNodeWithText("Save location").performScrollTo().performClick()
        ui.onNodeWithText("Choose folder").performClick()
        fun textButton(names: String) =
            By.clickable(true).text(Pattern.compile(names, Pattern.CASE_INSENSITIVE))

        fun clickPickerButton(selector: BySelector, timeoutMs: Long): Boolean {
            val end = android.os.SystemClock.elapsedRealtime() + timeoutMs
            while (android.os.SystemClock.elapsedRealtime() < end) {
                val button = device.wait(Until.findObject(selector), 500L) ?: continue
                try {
                    button.click()
                    return true
                } catch (_: StaleObjectException) {
                    // DocumentsUI can replace accessibility nodes during its navigation animation.
                }
            }
            return false
        }

        val choose =
            if (android.os.Build.VERSION.SDK_INT <= 29) By.res("android:id/button1")
            else textButton("Use this folder|Select|Choose|Save")
        Assert.assertTrue(
            "Folder picker selection button missing in " + device.currentPackageName,
            clickPickerButton(choose, 20000),
        )
        val storage = SharedStorage(ui.activity)
        val deadline = android.os.SystemClock.elapsedRealtime() + 15000
        val allow = textButton("Allow|OK")
        while (storage.tree == null && android.os.SystemClock.elapsedRealtime() < deadline) {
            clickPickerButton(allow, 500)
        }
        Assert.assertNotNull("Folder picker did not grant persistent access", storage.tree)
        val studio = Studio(ui.activity)
        val sample =
            studio.inspect(
                android.net.Uri.parse("android.resource://com.toolex/${R.drawable.studio_photo}")
            )
        val encoded = studio.encode(sample, Edit(format = "PNG", width = 80, height = 60))
        val resolver = ui.activity.contentResolver
        val first = storage.save(encoded.file, "Toolex-CI-export", "png", "image/png")
        val second = storage.save(encoded.file, "Toolex-CI-export", "png", "image/png")
        Assert.assertNotEquals(first, second)
        for (uri in listOf(first, second)) {
            Assert.assertTrue(DocumentsContract.getDocumentId(uri).startsWith("primary:Toolex/"))
            Assert.assertArrayEquals(
                encoded.file.readBytes(),
                resolver.openInputStream(uri)!!.use { it.readBytes() },
            )
        }
    }
}
