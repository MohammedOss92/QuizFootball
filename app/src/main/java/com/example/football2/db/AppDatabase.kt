package com.example.football2.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.football2.dao.GameControlDao
import com.example.football2.dao.HintDao
import com.example.football2.dao.LevelDao
import com.example.football2.dao.LogoDao
import com.example.football2.dao.LogoHintDao
import com.example.football2.dao.QuizDao
import com.example.football2.entity.HintEntity
import com.example.football2.entity.LevelEntity
import com.example.football2.entity.LogoEntity
import com.example.football2.entity.LogoHintEntity

@Database(
    entities = [LevelEntity::class, LogoEntity::class, HintEntity::class, LogoHintEntity::class],
    version = 2, // 🟢 الاصدار الثاني
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun quizDao(): QuizDao
    abstract fun levelDao(): LevelDao
    abstract fun logoDao(): LogoDao
    abstract fun hintDao(): HintDao
    abstract fun logoHintDao(): LogoHintDao
    abstract fun gameControlDao(): GameControlDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        // 🟢 Migration لنقل قاعدة البيانات من الاصدار 1 إلى 2 وإضافة عمود lo_hi_skip
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // ملاحظة: تأكد من اسم الجدول الخاص بـ LogoHintEntity (هنا logo_hints)
                db.execSQL("ALTER TABLE logo_hints ADD COLUMN lo_hi_skip INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "FootballLogoQuiz.db"
                )
                    .createFromAsset("database/FootballLogoQuiz")
                    .addMigrations(MIGRATION_1_2) // 🟢 تطبيق الـ Migration 1 -> 2
                    .fallbackToDestructiveMigration()
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}