package com.machinelibrary.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.machinelibrary.data.EPUB
import com.machinelibrary.data.Entry
import com.machinelibrary.repository

/** Why something would not open. [storeSearch] finds an app that can, when that is the fix. */
class OpenProblem(val title: String, val text: String, val storeSearch: String? = null)

/** Hands a link or document to the app that handles it. Returns null when that worked. */
fun openElsewhere(context: Context, e: Entry): OpenProblem? = try {
    val url = e.url
    context.startActivity(
        if (url != null) Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        else {
            val file = context.repository.assetFile(e.asset!!)
            if (!file.exists()) return OpenProblem("File missing", "The saved copy of “${e.title}” is no longer on this phone. Import it again, or restore a backup.")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file, e.originalName ?: file.name)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, e.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    )
    null
} catch (_: ActivityNotFoundException) {
    when {
        e.url != null -> OpenProblem("No browser found", "This phone has no app that opens web links.")
        e.mime == EPUB -> OpenProblem("An EPUB reader is needed", "No app on this phone opens EPUB books. Install a free one, then tap the book again.", "epub reader")
        else -> OpenProblem("A PDF reader is needed", "No app on this phone opens PDF files. Install a free one, then tap the manual again.", "pdf reader")
    }
}

fun searchStore(context: Context, words: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?c=apps&q=" + Uri.encode(words))))
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?c=apps&q=" + Uri.encode(words)))) }
    }
}
