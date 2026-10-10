package com.example.football2.repository

import com.example.football2.dao.ScoreDao

class ScoreRepository(private val scoreDao: ScoreDao) {

    suspend fun getCurrentScore(): Int {
        return scoreDao.getTotalScores() ?: 0
    }

    suspend fun addScore(score: Int) {
        scoreDao.addTotalScore(score)
    }

    suspend fun getCurrentScoreCount(): Int = scoreDao.getCurrentScoreCount()
}