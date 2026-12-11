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
import com.palan.hisaab.util.AccountPhotos
import kotlinx.coroutines.launch

/** A contact chosen from the phone's contacts: display name plus one phone number (digits and a leading +). */
/** [photoName] is the contact's photo already saved as an account photo, or null if they have none (or it couldn't be read). */
class PickedContact(val name: String, val phone: String, val photoName: String? = null)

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
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI
                ),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0).orEmpty().trim()
                    val phone = cursor.getString(1).orEmpty().filter { it.isDigit() || it == '+' }
                    val photoUri = cursor.getString(2)
                    if (name.isNotEmpty()) {
                        // The contact's photo is copied in as an account photo (best effort: a contact without one, or one the phone won't hand over, just has no photo).
                        scope.launch {
                            val photo = photoUri?.let { p ->
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { AccountPhotos.importFromUri(context, android.net.Uri.parse(p)) }.getOrNull()
                                }
                            }
                            latest(PickedContact(name, phone, photo))
                        }
                    }
                }
            }
        }.onFailure { Toast.makeText(context, "Couldn't read that contact", Toast.LENGTH_SHORT).show() }
    }
    return {
        runCatching { launcher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
            .onFailure { Toast.makeText(context, "No contacts app found", Toast.LENGTH_SHORT).show() }
    }
}
