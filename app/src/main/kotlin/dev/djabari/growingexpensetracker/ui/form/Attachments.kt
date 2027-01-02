package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.ui.AttachmentIntake
import dev.djabari.growingexpensetracker.ui.AttachmentTools
import dev.djabari.growingexpensetracker.ui.AttachmentViewer
import dev.djabari.growingexpensetracker.ui.Picked
import dev.djabari.growingexpensetracker.ui.Taken
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.preview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The pictures and PDFs of a transaction. Not a field that a layout can leave out, because then nobody would find it. A
 * file is copied as soon as it is chosen, but like everything in the form it only belongs to the transaction once that is saved.
 */
@Composable
internal fun Attachments(
    attachments: List<Attachment>, tools: AttachmentTools,
    /** While a file is being copied. Saving would leave it out. */
    onBusy: (Boolean) -> Unit,
    /** Gets what they are by then, because copying takes a moment. */
    onChange: ((List<Attachment>) -> List<Attachment>) -> Unit,
) {
    val folder = LocalContext.current.cacheDir
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    val change by rememberUpdatedState(onChange)
    val busy by rememberUpdatedState(onBusy)
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    /** The hash of the one on the whole screen. */
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }

    fun take(picked: List<Picked>) {
        if (picked.isEmpty()) return
        scope.launch {
            busy(true)
            problem = null
            try {
                picked.forEach { file ->
                    val taken = withContext(Dispatchers.IO) { AttachmentIntake(tools.store, folder).take(file.name, file.open).also { file.done() } }
                    when (taken) {
                        // Chosen twice, it is still one. More than fit are left out, and the text says how many do.
                        is Taken.Done -> change { before ->
                            when {
                                before.any { it.hash == taken.attachment.hash } -> before
                                before.size >= Attachment.MOST -> before.also { problem = R.string.attachments_most }
                                else -> before + taken.attachment
                            }
                        }
                        Taken.Unreadable -> problem = R.string.attachment_not_taken
                        Taken.TooLarge -> problem = R.string.attachment_too_large
                        Taken.NoRoom -> problem = R.string.attachment_no_room
                    }
                }
            } finally {
                busy(false)
            }
            touch(if (problem == null) Touch.DONE else Touch.REFUSED)
        }
    }

    val camera = tools.picker.camera(::take)
    val pictures = tools.picker.pictures(one = false, ::take)
    val files = tools.picker.files(one = false, ::take)
    if (attachments.isNotEmpty()) ChipRow { attachments.forEach { Thumbnail(it, tools.store) { viewing = it.hash } } }
    val about = Modifier.padding(horizontal = Space.edge + 4.dp)
    // Above the buttons, because below them it could be out of view.
    problem?.let {
        val number = if (it == R.string.attachments_most) Attachment.MOST else AttachmentIntake.MOST_PDF_MB
        Text(stringResource(it, number), about, palette.danger.content, style = MaterialTheme.typography.bodySmall)
    }
    if (attachments.size < Attachment.MOST) ChipRow {
        @Composable
        fun Add(text: Int, icon: Int, start: () -> Unit) = Chip(stringResource(text), false, { Icon(painterResource(icon), null, Modifier.size(20.dp), palette.primary) }, role = Role.Button) {
            // The keyboard would be in the way when the user comes back.
            focus.clearFocus()
            start()
        }
        if (camera != null) Add(R.string.take_photo, R.drawable.ic_camera, camera)
        Add(R.string.choose_picture, R.drawable.ic_picture, pictures)
        Add(R.string.choose_pdf, R.drawable.ic_file, files)
    }
    if (attachments.isNotEmpty() && !tools.isBackedUp) Text(stringResource(R.string.attachments_not_backed_up), about, palette.mutedInk, style = MaterialTheme.typography.bodySmall)

    attachments.find { it.hash == viewing }?.let { shown ->
        AttachmentViewer(
            shown, tools.store,
            onRemove = {
                viewing = null
                onChange { before -> before - shown }
            },
            onClose = { viewing = null },
        )
    }
}

@Composable
internal fun Thumbnail(attachment: Attachment, store: AttachmentStore, onOpen: () -> Unit) {
    val preview by produceState<ImageBitmap?>(null, attachment) { value = store.preview(attachment, SIDE) }
    val name = attachment.name
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(Radius.tile)).background(palette.panel).border(1.dp, palette.line, RoundedCornerShape(Radius.tile)).clickable(role = Role.Button, onClick = onOpen).semantics { contentDescription = name },
        Alignment.Center,
    ) {
        val image = preview
        if (image == null) Icon(painterResource(if (attachment.isPdf) R.drawable.ic_file else R.drawable.ic_picture), null, Modifier.size(28.dp), palette.mutedInk)
        // The top of a page or receipt says what it is.
        else Image(image, null, Modifier.fillMaxSize().padding(1.dp).clip(RoundedCornerShape(Radius.tile - 1.dp)), if (attachment.isPdf) Alignment.TopCenter else Alignment.Center, ContentScale.Crop)
        if (attachment.isPdf) Text("PDF", Modifier.align(Alignment.BottomStart).padding(4.dp).background(palette.primary, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp), palette.onPrimary, style = MaterialTheme.typography.labelSmall)
    }
}

private const val SIDE = 240
