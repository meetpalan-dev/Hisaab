package com.palan.hisaab.ui.common

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/** A contact chosen from the phone's contacts: display name plus one phone number (digits and a leading +). */
class PickedContact(val name: String, val phone: String)

/**
 * Returns a function that opens the system contact picker and reports the chosen contact to
 * [onPicked]. It picks from the phone-number list, which grants this app read access to just that
 * one selected row — so no READ_CONTACTS permission is needed or requested. The picker chooses one
 * contact at a time; call the returned function again to add another.
 */
@Composable
fun rememberContactPicker(onPicked: (PickedContact) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0).orEmpty().trim()
                    val phone = cursor.getString(1).orEmpty().filter { it.isDigit() || it == '+' }
                    if (name.isNotEmpty()) latest(PickedContact(name, phone))
                }
            }
        }.onFailure { Toast.makeText(context, "Couldn't read that contact", Toast.LENGTH_SHORT).show() }
    }
    return {
        runCatching { launcher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
            .onFailure { Toast.makeText(context, "No contacts app found", Toast.LENGTH_SHORT).show() }
    }
}
