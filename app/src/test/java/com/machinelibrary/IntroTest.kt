package com.machinelibrary

import android.content.Context
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntroTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val repo = ApplicationProvider.getApplicationContext<Context>().repository

    private fun see(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun practice(title: String, tap: String) {
        see(title)
        compose.onNodeWithText(tap).performScrollTo().performClick()
    }

    @Test fun `the practice run adds nothing until the first real folder, and shows once`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            see("Welcome to Machine Library")
            compose.onNodeWithText("Start").performClick()
            practice("Every machine has a folder", "Air Compressor")
            practice("Everything for that machine is inside", "Add")
            practice("Choose what you have", "Import files")
            practice("Found a useful video?", "Share")
            practice("Look for the gears", "Machine Library")
            practice("Pick the machine", "Save to Air Compressor")
            see("Need to change something?")
            compose.onNodeWithContentDescription("Options for Air Compressor").performScrollTo().performClick()
            see("Changes are in here")
            compose.onNodeWithText("Next").performClick()
            see("Keep a spare copy")
            compose.onNodeWithText("Next").performClick()
            see("Your turn")
            assertTrue(repo.library.value!!.entries.isEmpty())
            compose.onNodeWithText("Machine name").performTextInput("Boiler")
            compose.onNodeWithText("Create folder").performClick()
            see("Boiler")
            assertEquals(listOf("Boiler"), repo.library.value!!.entries.map { it.title })
        }
        ActivityScenario.launch(MainActivity::class.java).use { see("Search machines and manuals") }
    }
}
