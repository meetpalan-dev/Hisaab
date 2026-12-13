package com.palan.hisaab.ui.account

import com.palan.hisaab.ui.common.ThemedAlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun EditAccountDialog(
    currentName: String,
    currentPhone: String?,
    currentPhoto: String?,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String?, photoPath: String?) -> Unit,
    onDeleteAccount: () -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    var phone by remember { mutableStateOf(currentPhone ?: "") }
    var photo by remember { mutableStateOf(currentPhoto) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Picking a contact here fills in the phone number (the name stays as it is) and, if the account has no photo yet, the contact's photo.
    val pickContact = com.palan.hisaab.ui.common.rememberContactPicker { contact ->
        phone = contact.phone
        if (photo == null && contact.photoName != null) photo = contact.photoName
        else com.palan.hisaab.util.AccountPhotos.delete(context, contact.photoName)
    }

    ThemedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Account") },
        text = {
            Column {
                com.palan.hisaab.ui.common.AccountPhotoEditor(
                    name = name,
                    photoPath = photo,
                    onChange = { new ->
                        // A replaced photo that was only just picked (not the saved one) is discarded right away.
                        if (photo != null && photo != currentPhoto && photo != new) com.palan.hisaab.util.AccountPhotos.delete(context, photo)
                        photo = new
                    },
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone number (optional)") },
                    placeholder = { Text("For sending Hisab via SMS") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    trailingIcon = {
                        androidx.compose.material3.IconButton(onClick = pickContact) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Contacts, contentDescription = "Pick from contacts")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = onDeleteAccount, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Delete this account", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onSave(name, phone, photo) },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (photo != currentPhoto) com.palan.hisaab.util.AccountPhotos.delete(context, photo)
                onDismiss()
            }) { Text("Cancel") }
        }
    )
}
