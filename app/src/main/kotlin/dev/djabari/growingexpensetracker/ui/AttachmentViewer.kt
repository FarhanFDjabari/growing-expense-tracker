package dev.djabari.growingexpensetracker.ui

import android.graphics.Bitmap
import android.graphics.Color.WHITE
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.createBitmap
import androidx.core.view.WindowCompat
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The pages of a PDF, drawn by Android. It can only draw one at a time, and never after it was closed. */
internal class Pages private constructor(private val file: ParcelFileDescriptor, private val pdf: PdfRenderer) {
    private val oneAtATime = Mutex()
    private var isOpen = true
    val count = pdf.pageCount

    /** Null after it was closed. */
    suspend fun draw(page: Int, width: Int): Bitmap? = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            if (!isOpen) null else pdf.openPage(page).use {
                // A page can be as long as someone wants, and the phone's memory can't.
                val height = (width.toFloat() * it.height / it.width).roundToInt().coerceIn(1, width * LONGEST)
                createBitmap(width, height).apply {
                    eraseColor(WHITE)
                    it.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    suspend fun close() = withContext(NonCancellable) {
        oneAtATime.withLock {
            isOpen = false
            pdf.close()
            file.close()
        }
    }

    companion object {
        private const val LONGEST = 5

        /** Null if it is damaged or needs a password, as many salary slips do. */
        fun open(file: File): Pages? {
            val opened = try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } catch (_: IOException) {
                return null
            }
            return try {
                Pages(opened, PdfRenderer(opened))
            } catch (_: IOException) {
                null.also { opened.close() }
            } catch (_: SecurityException) {
                null.also { opened.close() }
            }
        }
    }
}

/** A small picture of what is in it. Null if there is none. */
internal suspend fun AttachmentStore.preview(attachment: Attachment, side: Int): ImageBitmap? {
    if (!attachment.isPdf) return withContext(Dispatchers.IO) { Pictures.read(file(attachment), side) }?.asImageBitmap()
    val pages = withContext(Dispatchers.IO) { Pages.open(file(attachment)) } ?: return null
    return try {
        if (pages.count == 0) null else pages.draw(0, side)?.asImageBitmap()
    } finally {
        pages.close()
    }
}

private sealed interface ViewedFile {
    data class Picture(val image: ImageBitmap) : ViewedFile
    data class Pdf(val pages: Pages) : ViewedFile
    data object Missing : ViewedFile
    data object Unreadable : ViewedFile
}

/** One attachment on the whole screen. */
@Composable
internal fun AttachmentViewer(attachment: Attachment, store: AttachmentStore, onRemove: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    fun hand(send: Boolean) {
        scope.launch { failed = !SharedFiles.hand(context, attachment, store, send) }
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // The window of a dialog doesn't know that the app's background goes on behind the clock.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val isLight = palette.background.luminance() > 0.5f
        SideEffect {
            if (window != null) WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = isLight
                isAppearanceLightNavigationBars = isLight
            }
        }
        Surface(Modifier.fillMaxSize(), color = palette.background) {
            Column(Modifier.systemBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(R.drawable.ic_close, R.string.close, onClose)
                    Text(attachment.name, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (store.has(attachment)) IconAction(R.drawable.ic_share, R.string.share_file) { hand(send = true) }
                    IconAction(R.drawable.ic_delete, R.string.delete, onRemove)
                }
                if (failed) Text(stringResource(R.string.no_app_for_it), Modifier.padding(horizontal = Space.edge), palette.danger.content)
                val shown by produceState<ViewedFile?>(null, attachment) { value = withContext(Dispatchers.IO) { open(attachment, store) } }
                when (val it = shown) {
                    null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    is ViewedFile.Picture -> Zoomable { Image(it.image, attachment.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    is ViewedFile.Pdf -> Pdf(it.pages)
                    ViewedFile.Missing -> About(stringResource(R.string.attachment_missing))
                    ViewedFile.Unreadable -> About(stringResource(R.string.attachment_unreadable)) {
                        TextButton({ hand(send = false) }) { Text(stringResource(R.string.open_elsewhere)) }
                    }
                }
            }
        }
    }
}

private fun open(attachment: Attachment, store: AttachmentStore): ViewedFile {
    if (!store.has(attachment)) return ViewedFile.Missing
    val file = store.file(attachment)
    return (if (attachment.isPdf) Pages.open(file)?.let { ViewedFile.Pdf(it) } else Pictures.read(file, AttachmentIntake.LONGEST_SIDE)?.let { ViewedFile.Picture(it.asImageBitmap()) }) ?: ViewedFile.Unreadable
}

@Composable
private fun About(text: String, more: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(text, color = palette.mutedInk, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        more()
    }
}

@Composable
private fun Pdf(pages: Pages) {
    // Not the scope of the screen, which ends with it.
    DisposableEffect(pages) { onDispose { CoroutineScope(Dispatchers.IO).launch { pages.close() } } }
    val list = rememberLazyListState()
    Zoomable(list) {
        LazyColumn(Modifier.fillMaxSize(), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(pages.count) { index ->
                // Twice as wide as the screen of most phones needs, so it stays sharp when it is enlarged.
                val page by produceState<ImageBitmap?>(null, pages, index) { value = pages.draw(index, PAGE_WIDTH)?.asImageBitmap() }
                val image = page
                if (image == null) Box(Modifier.fillMaxWidth().aspectRatio(0.7f).background(palette.quiet))
                else Image(image, stringResource(R.string.page_of, index + 1, pages.count), Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            }
        }
    }
}

private const val PAGE_WIDTH = 1600
private const val MOST_ZOOM = 6f

/** Enlarges [content] with two fingers, and moves it with one while it is large. What [list] can scroll, it goes on scrolling. */
@Composable
private fun Zoomable(list: LazyListState? = null, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize().clipToBounds().pointerInput(list) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                do {
                    // Before the list, which would take a movement up or down for itself.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val fingers = event.changes.count { it.pressed }
                    if (fingers > 1 || scale > 1f) {
                        val new = (scale * event.calculateZoom()).coerceIn(1f, MOST_ZOOM)
                        val change = new / scale
                        val middle = Offset(size.width / 2f, size.height / 2f)
                        val center = event.calculateCentroid(useCurrent = false).takeIf { it != Offset.Unspecified } ?: middle
                        // What is between the fingers stays there.
                        val wanted = (center - middle) * (1 - change) + offset * change + event.calculatePan()
                        val most = Offset(size.width * (new - 1) / 2, size.height * (new - 1) / 2)
                        scale = new
                        offset = Offset(wanted.x.coerceIn(-most.x, most.x), wanted.y.coerceIn(-most.y, most.y))
                        list?.dispatchRawDelta((offset.y - wanted.y) / new)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        ) { content() }
    }
}
