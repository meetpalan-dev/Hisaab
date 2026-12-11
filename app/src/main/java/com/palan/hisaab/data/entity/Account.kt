package com.palan.hisaab.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val phoneNumber: String? = null,
    /** Pinned accounts are listed first on the Home screen. */
    val pinned: Boolean = false,
    /** File name (in the app's private avatars folder) of this account's photo; null shows the initial instead. Not included in JSON backups. */
    val photoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
