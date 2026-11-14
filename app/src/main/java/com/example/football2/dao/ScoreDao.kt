package com.example.football2.dao

import androidx.room.Dao
import androidx.room.Query

@Dao
interface ScoreDao {

    // 🟢 استخدام COALESCE لضمان إرجاع 0 دائماً بدلاً من null إذا كان الجدول فارغاً
    @Query("SELECT COALESCE(SUM(total_score), 0) FROM app_score WHERE _scid = 1")
    suspend fun getTotalScores(): Int

    @Query("UPDATE app_score SET total_score = total_score + :score WHERE _scid = 1")
    suspend fun addTotalScore(score: Int)

    @Query("UPDATE app_score SET total_score = 0 WHERE _scid = 1")
    suspend fun resetScoreTable()

    // 🟢 ضمان إدراج صف افتراضي تلقائياً إذا لم يكن موجوداً لكي تعمل عمليات التحديث والخصم بسلاسة
    @Query("INSERT OR IGNORE INTO app_score (_scid, total_score) VALUES (1, 0)")
    suspend fun initializeScoreRow()

    @Query("SELECT COALESCE(total_score, 0) FROM app_score WHERE _scid = 1 LIMIT 1")
    suspend fun getCurrentScoreCount(): Int

    // لجلب الرصيد الحالي للتحقق منه عند الحاجة
    @Query("SELECT total_score FROM app_score WHERE _scid = 1")
    suspend fun getCurrentScore(): Int?

    @Query("UPDATE app_score SET total_score = total_score - :cost WHERE _scid = 1 AND total_score >= :cost")
    suspend fun deductGeneralScore(cost: Int): Int // يمكنك فحص عدد الصفوف المتأثرة للتأكد من توفر الرصيد
}