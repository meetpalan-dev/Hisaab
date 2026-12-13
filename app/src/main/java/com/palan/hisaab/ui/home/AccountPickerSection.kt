package com.palan.hisaab.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.palan.hisaab.data.entity.Account

/**
 * The "which account?" part of the Home screen's New Transaction window: one box where you either
 * tap an existing account (quick chips when empty, matching suggestions as you type) or just type a
 * new name — a new account is then created with the transaction. Contacts can fill name and number.
 *
 * [selectedId] is the chosen existing account, or null when the typed name should become a new one.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AccountPickerSection(
    accounts: List<Account>,
    query: String,
    selectedId: Long?,
    onQueryChange: (String) -> Unit,
    onSelect: (Account) -> Unit,
    onPickContact: () -> Unit
) {
    // "Me" first, then the rest as given (alphabetical).
    val ordered = accounts.sortedByDescending { it.name.equals("Me", ignoreCase = true) }
    val trimmed = query.trim()
    val exact = ordered.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
    // Nothing is listed until you start typing, so a long account list never fills the screen.
    val suggestions = if (trimmed.isEmpty()) emptyList() else ordered.filter { it.name.contains(trimmed, ignoreCase = true) }.take(5)

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Account") },
            placeholder = { Text("Type a name, or pick a contact") },
            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
            trailingIcon = {
                IconButton(onClick = onPickContact) { Icon(Icons.Filled.Contacts, contentDescription = "Pick from contacts") }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (suggestions.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { account ->
                    FilterChip(
                        selected = selectedId == account.id,
                        onClick = { onSelect(account) },
                        label = { Text(account.name) }
                    )
                }
            }
        }
        if (trimmed.isNotEmpty()) {
            Text(
                if (exact != null) "Adding to ${exact.name}" else "New account: $trimmed",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}
