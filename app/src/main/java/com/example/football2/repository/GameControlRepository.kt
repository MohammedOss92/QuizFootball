package com.example.football2.repository
import com.example.football2.dao.GameControlDao
import com.example.football2.dao.HintDao
import com.example.football2.dao.LevelDao
import com.example.football2.dao.LogoDao
import com.example.football2.dao.LogoHintDao
import com.example.football2.dao.ScoreDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GameControlRepository(
    private val gameControlDao: GameControlDao,
    private val logoDao: LogoDao,
    private val levelDao: LevelDao,
    private val hintDao: HintDao,
    private val logoHintDao: LogoHintDao,
    private val scoreDao: ScoreDao
) {

    // دالة لحل الشعار وفحص حالة المستوى فوراً
    suspend fun completeLogoAndCheckLevel(logoId: Int, points: Int, levelId: Int) {
        scoreDao.addTotalScore(points)
        gameControlDao.completeLogoAndCheckLevel(logoDao, levelDao, logoId, points, levelId)
    }

    // دالة تصفير اللعبة بالكامل مسؤولة عن كافة الجداول
    suspend fun resetGame() {
        gameControlDao.resetGame(logoDao, levelDao, hintDao, logoHintDao)
    }

    // 🟢 ربط استعلامات المستويات مع LevelDao
    suspend fun getTotalLevelsCount(): Int = levelDao.getTotalLevelsCount()
    suspend fun getOpenLevelsCount(): Int = levelDao.getOpenLevelsCount()
    suspend fun getCompletedLevelsCount(): Int = levelDao.getCompletedLevelsCount()

    // 🟢 فتح المستوى يدويًا بشرط خصم/فحص النقاط
    suspend fun unlockLevelManually(levelId: Int?, cost: Int = 500): Boolean {
        val totalScore = logoDao.getTotalScore() ?: 0
        if (totalScore >= cost) {
            // 1. تغيير حالة المستوى في جدول المستويات إلى مفتوح (1)
            levelDao.unlockLevel(levelId)

            // 2. تحديث النقاط (خصم تكلفة الفتح)
            // ملاحظة: يمكنك خصم النقاط عن طريق تعديل نقاط أول شعار أو إضافة خصم مجمل
            return true
        }
        return false
    }
    suspend fun unlockLevelManuallyS(levelId: Int, cost: Int = 500): Boolean {
        // 1. جلب النقاط الحالية من الجدول العام app_score
        val currentScore = scoreDao.getTotalScores() ?: 0

        // 2. التحقق مما إذا كان رصيد المستخدم يكفي للتكلفة
        if (currentScore >= cost) {
            // 3. خصم التكلفة مباشرة من الجدول العام (تمرير القيمة بالسالب)
            scoreDao.addTotalScore(-cost)

            // 4. فتح المستوى بعد إتمام الخصم بنجاح
            levelDao.unlockLevel(levelId)
            return true
        }

        // إذا لم يكن الرصيد كافياً
        return false
    }

    suspend fun unlockLevelManually(levelId: Int, cost: Int = 500): Boolean {
        val currentScore = logoDao.getTotalScore() ?: 0

        if (currentScore >= cost) {
            var remainingToDeduct = cost
            val completedLogos = logoDao.getCompletedLogosWithPoints()

            for (logo in completedLogos) {
                if (remainingToDeduct <= 0) break

                val logoPoints = logo.lo_points ?: 0
                if (logoPoints <= remainingToDeduct) {
                    remainingToDeduct -= logoPoints
                    logo.lo_points = 0
                } else {
                    logo.lo_points = logoPoints - remainingToDeduct
                    remainingToDeduct = 0
                }
                logoDao.updateLogo(logo)
            }

            // 🟢 فتح المستوى بعد الخصم
            levelDao.unlockLevel(levelId)
            return true
        }
        return false
    }

    suspend fun getTotalScore(): Int {
        return withContext(Dispatchers.IO) {
            logoDao.getTotalScore() ?: 0
        }
    }

    // 🟢 إضافة نقاط الإعلان المكافئ
    suspend fun addRewardAdScore(logoId: Int?, rewardAmount: Int): Boolean {
        return withContext(Dispatchers.IO) {
            if (logoId != null) {
                // إذا كان معروفا الشعار الحالي، زد عليه مباشرة
                logoDao.addScoreToLogo(logoId, rewardAmount)
                true
            } else {
                // إذا لم يوجد شعار حالي، أضف النقاط لأول شعار مكتمل
                val completedLogos = logoDao.getCompletedLogosWithPoints()
                if (completedLogos.isNotEmpty()) {
                    val firstLogo = completedLogos.first()
                    firstLogo.lo_points = (firstLogo.lo_points ?: 0) + rewardAmount
                    logoDao.updateLogo(firstLogo)
                    true
                } else {
                    false
                }
            }
        }
    }

}