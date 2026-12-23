package com.machinelibrary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.machinelibrary.R
import com.machinelibrary.data.Entry
import com.machinelibrary.data.JPEG
import com.machinelibrary.data.Kind
import com.machinelibrary.data.PDF

/** One thing to do. With a [button] he reads and goes on; without one he taps the outlined control in [practice]. */
private class Step(
    val title: String,
    val text: String,
    val button: String? = null,
    val practice: @Composable ColumnScope.(next: () -> Unit) -> Unit = {},
)

private fun sample(kind: Kind, title: String, color: String? = null, mime: String? = null, domain: String? = null) =
    Entry(title, null, kind, title, true, 0, 0, color = color, mime = mime, domain = domain)

private val machine = sample(Kind.FOLDER, "Air Compressor", color = "brass")
private val manual = sample(Kind.FILE, "Service manual", mime = PDF)
private val photo = sample(Kind.FILE, "Motor", mime = JPEG)

private val steps = listOf(
    Step(
        "Welcome to Machine Library", "Your manuals, photos and videos, kept together by machine. Try it here first. Nothing you tap in this practice changes anything.",
        "Start",
    ),
    Step("Every machine has a folder", "Tap the folder to open it.") { next ->
        EntryCard(machine, 2, next, next, false, Modifier.widthIn(max = 200.dp).target())
    },
    Step("Everything for that machine is inside", "To put something in, tap Add.") { next ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EntryCard(manual, 0, {}, {}, false, Modifier.weight(1f))
            EntryCard(photo, 0, {}, {}, false, Modifier.weight(1f))
        }
        ExtendedFloatingActionButton(next, Modifier.align(Alignment.End).target(MaterialTheme.shapes.large), shape = MaterialTheme.shapes.large) {
            Glyph(R.drawable.ic_plus, null, Modifier.padding(end = 8.dp))
            Text("Add", style = MaterialTheme.typography.labelLarge)
        }
    },
    Step("Choose what you have", "For a PDF manual on this phone, tap Import files.") { next ->
        Panel {
            SheetRow(R.drawable.ic_link_simple, "Paste link") {}
            Box(Modifier.target()) { SheetRow(R.drawable.ic_file_plus, "Import files", onClick = next) }
            SheetRow(R.drawable.ic_image, "Add photos") {}
            SheetRow(R.drawable.ic_folder_plus, "New folder") {}
        }
    },
    Step("Found a useful video?", "You can save it straight from YouTube. Under the video, tap Share.") { next ->
        Panel {
            Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f).background(Ink), Alignment.Center) {
                Glyph(R.drawable.ic_play_fill, null, size = 48.dp, tint = Color.White)
            }
            Text("Changing compressor oil", Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.padding(start = 12.dp, bottom = 12.dp).target()) {
                SecondButton("Share", icon = R.drawable.ic_share_fat, onClick = next)
            }
        }
    },
    Step("Look for the gears", "Tap Machine Library. On your phone you may have to swipe sideways, or tap More, to find it.") { next ->
        Panel {
            Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.SpaceEvenly) {
                ShareTarget("Messages") { Text("M", style = MaterialTheme.typography.titleLarge) }
                ShareTarget("Machine Library", Modifier.target(), next) { GearMark(34.dp) }
                ShareTarget("Email") { Text("E", style = MaterialTheme.typography.titleLarge) }
            }
        }
    },
    Step("Pick the machine", "Tap the folder it belongs to, and it's saved. This works from Chrome, Udemy and other apps too.") { next ->
        Panel {
            Box(Modifier.target()) {
                ActionRow("Save to Air Compressor", next, note = "In Library") { FolderArt(machine, true, Modifier.size(56.dp, 42.dp)) }
            }
        }
    },
    Step("Need to change something?", "Every card has three dots. Tap them.") { next ->
        EntryCard(machine, 3, {}, next, false, Modifier.widthIn(max = 200.dp), Modifier.target(CircleShape))
    },
    Step("Changes are in here", "Rename it, move it, give a folder a color or a photo, or delete it.", "Next") {
        Panel {
            SheetRow(R.drawable.ic_pencil_simple, "Rename") {}
            SheetRow(R.drawable.ic_folder_open, "Move to another folder") {}
            SheetRow(R.drawable.ic_palette, "Change color") {}
            SheetRow(R.drawable.ic_trash, "Delete", danger = true) {}
        }
    },
    Step("Keep a spare copy", "Your library is only on this phone. Now and then, tap the three dots at the top of the main screen and choose Backup & restore.", "Next") {
        Panel { SheetRow(R.drawable.ic_archive, "Backup & restore") {} }
    },
)

/** A short practice run on stand-in cards. It ends by making his first real folder, if there is none yet. */
@Composable
fun IntroScreen(emptyLibrary: Boolean, onClose: () -> Unit, onFirstFolder: (String) -> Unit) {
    var at by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    val next = { at++; Unit }
    BackHandler(at > 0) { at-- }
    // The gears move on a notch with every step he completes.
    val turn by animateFloatAsState(at * 75f, tween(600), label = "gears")
    val step = steps.getOrNull(at)

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (at > 0) IconButton({ at-- }) { Glyph(R.drawable.ic_arrow_left, "Previous step") } else Box(Modifier.size(12.dp))
            LinearProgressIndicator({ at / steps.size.toFloat() }, Modifier.weight(1f), color = Brass, drawStopIndicator = {})
            if (step != null) TextButton(onClose) { Text("Skip") } else Box(Modifier.size(12.dp))
        }
        key(at) {
            Column(
                Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
                Arrangement.spacedBy(12.dp, if (at == 0) Alignment.CenterVertically else Alignment.Top), Alignment.CenterHorizontally,
            ) {
                GearMark(if (at == 0) 140.dp else 72.dp) { turn }
                Text(
                    step?.title ?: if (emptyLibrary) "Your turn" else "That's it",
                    Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
                )
                Text(
                    step?.text ?: ((if (emptyLibrary) "Which machine do you want to start with? " else "") +
                        "To see this again, choose How to use from the three dots at the top."),
                    Modifier.padding(bottom = 12.dp), textAlign = TextAlign.Center,
                )
                if (step != null) step.practice(this, next)
                else if (emptyLibrary) OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Machine name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions { if (name.isNotBlank()) onFirstFolder(name) },
                )
            }
        }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            if (step?.button != null) MainButton(step.button, Modifier.fillMaxWidth(), onClick = next)
            if (step == null) {
                if (emptyLibrary) {
                    MainButton("Create folder", Modifier.fillMaxWidth(), R.drawable.ic_folder_plus, name.isNotBlank()) { onFirstFolder(name) }
                    SecondButton("Not now", Modifier.fillMaxWidth(), onClick = onClose)
                } else MainButton("Done", Modifier.fillMaxWidth(), onClick = onClose)
            }
        }
    }
}

/** Outlines the one thing to tap, breathing slowly so the eye finds it. */
@Composable
private fun Modifier.target(shape: Shape = MaterialTheme.shapes.medium): Modifier {
    val strength by rememberInfiniteTransition(label = "target")
        .animateFloat(1f, .6f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "target")
    return border(4.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = strength), shape)
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surface) { Column(content = content) }

@Composable
private fun ShareTarget(name: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, icon: @Composable () -> Unit) = Column(
    modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(8.dp).widthIn(max = 84.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    val own = colorResource(R.color.launcher_bg)
    Box(Modifier.size(56.dp).background(if (onClick != null) own else MaterialTheme.colorScheme.surfaceVariant, CircleShape), Alignment.Center) { icon() }
    Text(name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
}
