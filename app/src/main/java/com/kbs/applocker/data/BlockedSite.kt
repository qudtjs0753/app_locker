package com.kbs.applocker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName= "blocked_sites")
data class BlockedSite(@PrimaryKey(autoGenerate = true) val id: Int = 0, val domain: String)