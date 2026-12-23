package com.machinelibrary

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.machinelibrary.data.Library
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShareTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun share(text: String) = ActivityScenario.launch<ShareActivity>(
        Intent(context, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    )

    /** Polls, because the app needs this same main thread to finish saving. */
    private fun library(until: (Library) -> Boolean): Library {
        compose.waitUntil(10_000) { context.repository.library.value?.let(until) == true }
        return context.repository.library.value!!
    }

    private fun tap(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).performClick()
    }

    // One test, because AndroidX keeps the first Application it sees for the whole test process.
    @Test fun `sharing saves in one tap, can be undone, corrected and replaced`() {
        val folder = runBlocking { context.repository.createFolder("Air Compressor", null) }
        library { it[folder] != null }

        share("https://youtu.be/dQw4w9WgXcQ").use {
            tap("Save to Air Compressor")
            assertEquals("https://youtu.be/dQw4w9WgXcQ", library { it.children(folder).size == 1 }.children(folder).single().url)
            tap("Undo")
            library { it.children(folder).isEmpty() }
        }
        share("no address").use {
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("no address")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("no address").performTextReplacement("skf.com/bearings")
            tap("Continue")
            tap("Save to Air Compressor")
            assertEquals("https://skf.com/bearings", library { it.children(folder).size == 1 }.children(folder).single().url)
        }
        share("https://a.com/first-page").use { open ->
            open.onActivity { it.onNewIntent(Intent(it.intent).putExtra(Intent.EXTRA_TEXT, "https://a.com/second-page")) }
            tap("Save to Air Compressor")
            assertEquals("https://a.com/second-page", library { it.children(folder).size == 2 }.children(folder).last().url)
        }
    }
}
