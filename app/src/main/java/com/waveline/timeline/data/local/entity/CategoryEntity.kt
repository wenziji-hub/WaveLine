package com.waveline.timeline.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val colorHex: Long,
    val iconKey: String,
    val sortOrder: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis()
)
