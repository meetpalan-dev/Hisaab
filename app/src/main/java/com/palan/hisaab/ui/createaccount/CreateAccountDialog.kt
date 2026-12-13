package com.palan.hisaab.ui.createaccount

import com.palan.hisaab.ui.common.ThemedAlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import com.palan.hisaab.ui.common.rememberContactPicker
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
fun CreateAccountDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, startingBalance: String, phoneNumber: String, photoPath: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Fills name, phone and (if the contact has one) photo from a chosen contact; all stay editable afterwards.
    val pickContact = rememberContactPicker { contact ->
        name = contact.name
        phoneNumber = contact.phone
        if (contact.photoName != null) {
            if (photo != null && photo != contact.photoName) com.palan.hisaab.util.AccountPhotos.delete(context, photo)
            photo = contact.photoName
        }
    }

    ThemedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Account") },
        text = {
            Column {
                com.palan.hisaab.ui.common.AccountPhotoEditor(
                    name = name,
                    photoPath = photo,
                    onChange = { new ->
                        if (photo != null && photo != new) com.palan.hisaab.util.AccountPhotos.delete(context, photo)
                        photo = new
                    },
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                OutlinedButton(
                    onClick = pickContact,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Icon(Icons.Filled.Contacts, contentDescription = null)
                    Text("  Pick from contacts")
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name") },
                    placeholder = { Text("e.g. Rudra, Cash Balance") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it },
                    label = { Text("Phone number (optional)") },
                    placeholder = { Text("For sending Hisab via SMS") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name, "", phoneNumber, photo) },
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = { com.palan.hisaab.util.AccountPhotos.delete(context, photo); onDismiss() }) { Text("Cancel") }
        }
    )
}
