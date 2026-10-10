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
import com.example.football2.dao.ScoreDao
import com.example.football2.entity.HintEntity
import com.example.football2.entity.LevelEntity
import com.example.football2.entity.LogoEntity
import com.example.football2.entity.LogoHintEntity
import com.example.football2.entity.ScoreEntity

@Database(
    entities = [
        LevelEntity::class,
        LogoEntity::class,
        HintEntity::class,
        LogoHintEntity::class,
        ScoreEntity::class
    ],
    version = 3, // 🟢 تم رفع الإصدار إلى 3 لتجنب خطأ تطابق الهيكل
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun quizDao(): QuizDao
    abstract fun levelDao(): LevelDao
    abstract fun logoDao(): LogoDao
    abstract fun hintDao(): HintDao
    abstract fun logoHintDao(): LogoHintDao
    abstract fun gameControlDao(): GameControlDao
    abstract fun scoreDao(): ScoreDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        // Migration من 1 إلى 2 (إضافة عمود lo_hi_skip)
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE logo_hints ADD COLUMN lo_hi_skip INTEGER NOT NULL DEFAULT 0")
            }
        }

        // Migration من 2 إلى 3 (إنشاء جدول app_score للسكور العام وإدخال القيمة الافتراضية)
// Migration من 2 إلى 3 (إنشاء جدول app_score بالشكل الذي يتطابق تماماً مع Entity)
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS "app_score" (
                        "_scid" INTEGER NOT NULL,
                        "total_score" INTEGER,
                        PRIMARY KEY("_scid")
                    )
                """)
                db.execSQL("INSERT OR IGNORE INTO app_score (_scid, total_score) VALUES (1, 0)")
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3) // 🟢 تضمين الـ Migrations بالترتيب
                    .fallbackToDestructiveMigration() // 🟢 إعادة الإنشاء التلقائي كخيار أمان إضافي
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}