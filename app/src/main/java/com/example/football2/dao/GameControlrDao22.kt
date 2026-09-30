package com.example.football2.dao

import androidx.room.Dao
import androidx.room.Query

@Dao
interface GameControlrDao22 {

    // 1. جلب النقاط الحالية
    @Query("SELECT score FROM game_control WHERE id = 1")
    suspend fun getScore(): Int?

    // 2. تحديث النقاط (سواء بالإضافة أو الخصم)
    @Query("UPDATE game_control SET score = :newScore WHERE id = 1")
    suspend fun updateScore(newScore: Int)

    // 3. تعليم الشعار كـ "محلول" عند التخطي
    @Query("UPDATE logos SET loSolved = 1 WHERE _loid = :logoId")
    suspend fun markLogoAsSolved(logoId: Int)
}