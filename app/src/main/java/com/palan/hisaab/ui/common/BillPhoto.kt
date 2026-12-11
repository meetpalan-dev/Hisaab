package com.palan.hisaab.ui.common

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.palan.hisaab.util.BillPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Two ways to attach a bill photo; each reports the stored file name through the callback given to [rememberBillPhotoPicker]. */
class BillPhotoActions(val takePhoto: () -> Unit, val pickFromGallery: () -> Unit)

/**
 * Camera capture and gallery pick. The camera writes to a private temp file shared through the
 * app's FileProvider (no camera permission needed), the gallery uses the system photo picker (no
 * storage permission needed); either way the image is downscaled and stored in the app's own
 * folder before [onStored] is called.
 */
@Composable
fun rememberBillPhotoPicker(
    // Where the picked image is stored; bill photos by default, account photos pass their own.
    importFile: (android.content.Context, File) -> String? = BillPhotos::importFromFile,
    importUri: (android.content.Context, Uri) -> String? = BillPhotos::importFromUri,
    onStored: (String) -> Unit
): BillPhotoActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onStored)
    val pendingFile = remember { mutableStateOf<File?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingFile.value
        pendingFile.value = null
        if (ok && file != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) { importFile(context, file).also { file.delete() } }
                if (name != null) latest(name)
            }
        } else file?.delete()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) { importUri(context, uri) }
                if (name != null) latest(name)
            }
        }
    }
    return BillPhotoActions(
        takePhoto = {
            val file = BillPhotos.newCameraFile(context)
            pendingFile.value = file
            val uri = FileProvider.getUriForFile(context, "com.palan.hisaab.fileprovider", file)
            camera.launch(uri)
        },
        pickFromGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    )
}

/** A small rounded preview of a stored bill photo; tap to enlarge. */
@Composable
fun BillThumbnail(photoName: String, modifier: Modifier = Modifier, size: Dp = 72.dp, onClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photoName) {
        value = withContext(Dispatchers.IO) { BillPhotos.decodeSampled(context, photoName, 256)?.asImageBitmap() }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val b = bitmap
        if (b != null) Image(b, contentDescription = "Bill photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Filled.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Full-screen view of a bill photo. Opened above whatever dialog is showing; tap anywhere or the X to close. */
@Composable
fun BillPhotoViewer(photoName: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photoName) {
        value = withContext(Dispatchers.IO) { BillPhotos.decodeSampled(context, photoName, 2000)?.asImageBitmap() }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onDismiss)) {
            bitmap?.let { Image(it, contentDescription = "Bill photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}
