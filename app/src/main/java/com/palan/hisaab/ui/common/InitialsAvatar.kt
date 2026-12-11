package com.palan.hisaab.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Circular initial(s) avatar, e.g. "Rudra" -> "R", "Anjar Fashion" -> "A". */
@Composable
fun InitialsAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** The "Me" account's avatar — a person icon instead of an initial, so the personal hisab stands apart from everyone else's at a glance. */
@Composable
fun MeAvatar(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Filled.Person,
            contentDescription = "Me",
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(size * 0.58f)
        )
    }
}

/** An account's avatar: its photo if it has one, otherwise the initial (or Me / UPI marks where those apply). */
@Composable
fun AccountAvatar(name: String, photoPath: String?, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    if (photoPath != null) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val bitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photoPath) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.palan.hisaab.util.AccountPhotos.decode(context, photoPath)?.asImageBitmap()
            }
        }
        val b = bitmap
        if (b != null) {
            androidx.compose.foundation.Image(
                b,
                contentDescription = name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = modifier.size(size).clip(CircleShape)
            )
            return
        }
    }
    when {
        name.equals("Me", ignoreCase = true) -> MeAvatar(modifier, size)
        name.equals(com.palan.hisaab.data.UPI_ACCOUNT_NAME, ignoreCase = true) -> UpiAvatar(modifier, size)
        else -> InitialsAvatar(name, modifier, size)
    }
}

/**
 * Photo picker used by Create/Edit Account: the current avatar with a tap-to-change menu
 * (camera, gallery, remove). [onChange] gets the new stored file name, or null when removed.
 */
@Composable
fun AccountPhotoEditor(name: String, photoPath: String?, onChange: (String?) -> Unit, modifier: Modifier = Modifier) {
    var menu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val actions = rememberBillPhotoPicker(
        importFile = com.palan.hisaab.util.AccountPhotos::importFromFile,
        importUri = com.palan.hisaab.util.AccountPhotos::importFromUri
    ) { stored -> onChange(stored) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box {
            Box(modifier = Modifier.clip(CircleShape).clickable { menu = true }) {
                AccountAvatar(name.ifBlank { "?" }, photoPath, size = 64.dp)
            }
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Take photo") },
                    leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.PhotoCamera, contentDescription = null) },
                    onClick = { menu = false; actions.takePhoto() }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Choose from gallery") },
                    leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.PhotoLibrary, contentDescription = null) },
                    onClick = { menu = false; actions.pickFromGallery() }
                )
                if (photoPath != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Remove photo") },
                        leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Delete, contentDescription = null) },
                        onClick = { menu = false; onChange(null) }
                    )
                }
            }
        }
        Text(
            if (photoPath == null) "Add photo" else "Change photo",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp).clickable { menu = true }
        )
    }
}
