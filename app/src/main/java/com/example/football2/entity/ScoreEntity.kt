package com.example.football2.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_score")
data class ScoreEntity(
    @PrimaryKey
    @ColumnInfo(name = "_scid")
    val scid: Int = 1,

    @ColumnInfo(name = "total_score")
    val totalScore: Int? = 0
)