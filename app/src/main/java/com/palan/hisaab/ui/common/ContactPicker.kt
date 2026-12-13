package com.palan.hisaab.ui.common

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.palan.hisaab.util.AccountPhotos
import com.palan.hisaab.util.BillPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A contact chosen from the phone's contacts: name, one phone number (digits and a leading +), and their photo saved as an account photo if they have one. */
class PickedContact(val name: String, val phone: String, val photoName: String? = null)

private class PendingContact(val name: String, val phone: String, val contactId: Long, val photoUri: String?)

/**
 * Returns a function that opens the system contact picker and reports the chosen contact to
 * [onPicked]. The name and number come from the one row the user picked, which needs no
 * permission. A contact's photo is not covered by that, so the first time a contact is picked the
 * app asks for the contacts permission; if it's refused the contact still comes through, just
 * without a photo. The picker chooses one contact at a time; call the returned function again for
 * another.
 */
@Composable
fun rememberContactPicker(onPicked: (PickedContact) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onPicked)
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingContact?>(null) }

    fun finish(contact: PendingContact, withPhoto: Boolean) {
        scope.launch {
            val photo = if (withPhoto) withContext(Dispatchers.IO) { loadContactPhoto(context, contact) } else null
            latest(PickedContact(contact.name, contact.phone, photo))
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.let { finish(it, granted) }
        pending = null
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null) return@rememberLauncherForActivityResult
        val picked = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID
                ),
                null, null, null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val name = cursor.getString(0).orEmpty().trim()
                if (name.isEmpty()) return@use null
                PendingContact(
                    name = name,
                    phone = cursor.getString(1).orEmpty().filter { it.isDigit() || it == '+' },
                    contactId = cursor.getLong(3),
                    photoUri = cursor.getString(2)
                )
            }
        }.getOrNull()
        if (picked == null) {
            Toast.makeText(context, "Couldn't read that contact", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            finish(picked, withPhoto = true)
        } else {
            pending = picked
            permission.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    return {
        runCatching { launcher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
            .onFailure { Toast.makeText(context, "No contacts app found", Toast.LENGTH_SHORT).show() }
    }
}

/** Copies the contact's photo into the app as an account photo. Null if they have none or it can't be read. */
private fun loadContactPhoto(context: Context, contact: PendingContact): String? = runCatching {
    val resolver = context.contentResolver
    val stream = ContactsContract.Contacts.openContactPhotoInputStream(
        resolver,
        ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.contactId),
        true
    ) ?: contact.photoUri?.let { resolver.openInputStream(android.net.Uri.parse(it)) } ?: return null
    val temp = BillPhotos.newCameraFile(context)
    stream.use { input -> temp.outputStream().use { input.copyTo(it) } }
    AccountPhotos.importFromFile(context, temp).also { temp.delete() }
}.getOrNull()
