package com.example.football2.repository

import com.example.football2.dao.LogoDao
import com.example.football2.dao.ScoreDao
import com.example.football2.entity.LogoEntity

class LogoRepository(private val logoDao: LogoDao,private val scoreDao: ScoreDao) {

    suspend fun getTotalScore(): Int = logoDao.getTotalScore() ?: 0

    suspend fun getTotalLogosCount(): Int = logoDao.getTotalLogosCount()

    suspend fun getCompletedLogosCount(): Int = logoDao.getCompletedLogosCount()

    suspend fun getCompletedLogosCountByLevel(levelId: Int): Int =
        logoDao.getCompletedLogosCountByLevel(levelId)

    suspend fun getGoldMedalsCount(): Int = logoDao.getGoldMedalsCount()

    suspend fun getSilverMedalsCount(): Int = logoDao.getSilverMedalsCount()

    suspend fun getBronzeMedalsCount(): Int = logoDao.getBronzeMedalsCount()

    suspend fun getOneLogo(logoId: Int): LogoEntity? = logoDao.getOneLogo(logoId)

    suspend fun getLogosCountByLevel(levelId: Int): Int = logoDao.getLogosCountByLevel(levelId)

    suspend fun getLevelLogos(levelId: Int): List<LogoEntity> = logoDao.getLevelLogos(levelId)

    suspend fun getPrevLogo(logoId: Int, levelId: Int): LogoEntity? = logoDao.getPrevLogo(logoId, levelId)

    suspend fun getNextLogo(logoId: Int, levelId: Int): LogoEntity? = logoDao.getNextLogo(logoId, levelId)

    suspend fun addLetterHintPos(logoId: Int, pos: String) {
        logoDao.addLetterHintPos(logoId, pos)
    }

    suspend fun insertLogo(logo: LogoEntity) {
        logoDao.insertLogo(logo)
    }

    suspend fun getLogoById(logoId: Int): LogoEntity? = logoDao.getLogoById(logoId)

    suspend fun getQuestionText(logoId: Int): String? = logoDao.getLogoInfoById(logoId)






    suspend fun addScore(amount: Int = 50) {
        logoDao.addScorePoints(amount)
    }

    // خصم نقاط التلميح للشعار الحالي
    suspend fun deductHintPoints(logoId: Int) {
        logoDao.deductLogoPoints(logoId, deductAmount = 10, minPoints = 10)
    }

    // خصم نقاط التخطي للشعار الحالي
    suspend fun deductSkipPoints(logoId: Int) {
        logoDao.deductLogoPoints(logoId, deductAmount = 50, minPoints = 10)
    }

    // عند الإجابة الصحيحة: حفظ الشعار المكتمل وإضافة رصيده للهيدر العام
    suspend fun handleLogoCorrectAnswer(logoId: Int, finalEarnedPoints: Int) {
        logoDao.markLogoCompleted(logoId, finalEarnedPoints)
        scoreDao.addTotalScore(finalEarnedPoints)
    }

    // فتح مستوى مغلق مع التحقق من توفر الرصيد الكافي في الهيدر العام
    suspend fun unlockLevel(levelCost: Int, onSuccess: () -> Unit, onFail: () -> Unit) {
        // يمكنك جلب الرصيد الحالي أولاً للتأكد
        // (إذا كان لديك دالة في scoreDao تُرجع الـ Score الحالي)
        // أو الاعتماد على دالة الخصم المشروطة في الـ SQL

        val affectedRows = scoreDao.deductGeneralScore(levelCost)

        if (affectedRows > 0) {
            // تم الخصم بنجاح (الرصيد كان كافياً)
            onSuccess()
        } else {
            // الرصيد غير كافٍ
            onFail()
        }
    }
}