package com.machinelibrary.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.machinelibrary.R
import com.machinelibrary.data.EPUB
import com.machinelibrary.data.Entry
import com.machinelibrary.data.Kind
import com.machinelibrary.data.Links
import com.machinelibrary.data.PDF
import com.machinelibrary.data.Preview
import com.machinelibrary.repository
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Glyph(@DrawableRes icon: Int, label: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), label, modifier.size(size), tint)

/** What a card is, in a word and an icon. */
@Composable
fun typeCue(e: Entry): Pair<Int, String> = when {
    e.kind == Kind.FOLDER -> R.drawable.ic_folder to "Folder"
    Links.isYouTube(e.domain) -> R.drawable.ic_youtube_logo to "YouTube"
    Links.isUdemy(e.domain) -> R.drawable.ic_graduation_cap to "Udemy"
    e.kind == Kind.LINK -> R.drawable.ic_globe_simple to e.domain.orEmpty()
    e.mime == PDF -> R.drawable.ic_file_pdf to "PDF"
    e.mime == EPUB -> R.drawable.ic_book_open to "EPUB book"
    else -> R.drawable.ic_image to "Photo"
}

/** The picture area of a card: a folder, a full photo, a page on a desk, or the type icon. */
@Composable
fun EntryArt(e: Entry, hasContents: Boolean, modifier: Modifier = Modifier, iconSize: Dp = 48.dp) {
    if (e.kind == Kind.FOLDER) return FolderArt(e, hasContents, modifier)
    val repo = LocalContext.current.repository
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
        if (e.preview != Preview.READY) {
            Glyph(typeCue(e).first, null, size = iconSize, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (e.mime == PDF) {
            AsyncImage(
                repo.thumbFile(e.id), null,
                Modifier.fillMaxSize().padding(start = iconSize / 2, end = iconSize / 2, top = iconSize / 4)
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(Color.White),
                alignment = Alignment.TopCenter, contentScale = ContentScale.Crop,
            )
        } else {
            AsyncImage(repo.thumbFile(e.id), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (Links.isYouTube(e.domain)) Box(
                Modifier.size(iconSize * 0.9f).background(Ink.copy(alpha = .82f), CircleShape), Alignment.Center,
            ) { Glyph(R.drawable.ic_play_fill, null, size = iconSize * 0.45f, tint = Color.White) }
        }
    }
}

/**
 * A folder always keeps its folder outline: tab at the back, painted front. A cover sits inside it like a print,
 * so it never looks like a loose photo. Without a cover, a sheet of paper shows when the folder has something in it.
 */
@Composable
fun FolderArt(e: Entry, hasContents: Boolean, modifier: Modifier = Modifier) {
    val paint = folderPaint[e.color]?.second ?: folderPaint.getValue("steel").second
    val cover = e.cover
    Box(
        modifier.drawWithCache {
            val r = size.height * .05f
            val tabW = size.width * .4f
            val tabH = size.height * .11f
            val back = Path().apply {
                moveTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(tabW - tabH / 2, 0f)
                lineTo(tabW + tabH / 2, tabH)
                lineTo(size.width - r, tabH)
                quadraticTo(size.width, tabH, size.width, tabH + r)
                lineTo(size.width, size.height - r)
                quadraticTo(size.width, size.height, size.width - r, size.height)
                lineTo(r, size.height)
                quadraticTo(0f, size.height, 0f, size.height - r)
                close()
            }
            val frontTop = size.height * if (cover != null) .8f else .28f
            onDrawWithContent {
                drawPath(back, lerp(paint, Color.Black, .28f))
                if (cover == null && hasContents) drawRoundRect(
                    Color(0xFFF4F6F7), Offset(size.width * .06f, size.height * .18f),
                    Size(size.width * .88f, size.height * .4f), CornerRadius(r / 2),
                )
                drawContent()
                drawRoundRect(paint, Offset(0f, frontTop), Size(size.width, size.height - frontTop), CornerRadius(r))
                drawLine(
                    lerp(paint, Color.White, .35f), Offset(r, frontTop + 1.dp.toPx()),
                    Offset(size.width - r, frontTop + 1.dp.toPx()), 1.5.dp.toPx(),
                )
            }
        }
    ) {
        if (cover != null) AsyncImage(
            LocalContext.current.repository.assetFile(cover), null,
            Modifier.fillMaxWidth(.9f).fillMaxSize(.76f).align(BiasAlignment(0f, .28f)).clip(RoundedCornerShape(3.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}

private const val BIG = 12
private const val SMALL = 8

/** Interlocking brass and steel gears. The teeth mesh at any [turn] (degrees of the big gear). */
@Composable
fun GearMark(size: Dp, modifier: Modifier = Modifier, turn: () -> Float = { 0f }) {
    val steel = MaterialTheme.colorScheme.outline
    val brass = Brass
    Canvas(modifier.size(size)) {
        val m = this.size.width / 21.5f // tooth module: both gears share it, which is what lets them mesh
        val direction = -40f
        val distance = m * (BIG + SMALL) / 2
        val a = Offset(m * 6.9f, this.size.height - m * 6.9f)
        val b = a + Offset(cos(direction.rad) * distance, sin(direction.rad) * distance)
        val t = turn()
        gear(BIG, m, a, direction + t, brass)
        gear(SMALL, m, b, direction + 180 + 180f / SMALL - t * BIG / SMALL, steel)
    }
}

private val Float.rad get() = this * PI.toFloat() / 180

private fun androidx.compose.ui.graphics.drawscope.DrawScope.gear(teeth: Int, m: Float, at: Offset, degrees: Float, color: Color) {
    val outer = m * (teeth / 2f + .8f)
    val inner = m * (teeth / 2f - 1f)
    val pitch = 2 * PI.toFloat() / teeth
    val path = Path().apply {
        fillType = PathFillType.EvenOdd
        for (i in 0 until teeth) for ((r, o) in listOf(inner to -.31f, outer to -.16f, outer to .16f, inner to .31f)) {
            val angle = (i + o) * pitch
            if (isEmpty) moveTo(r * cos(angle), r * sin(angle)) else lineTo(r * cos(angle), r * sin(angle))
        }
        close()
        addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, inner * .45f))
    }
    translate(at.x, at.y) { rotate(degrees, Offset.Zero) { drawPath(path, color) } }
}
