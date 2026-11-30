package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.example.security.KeystoreCryptoManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
  entities = [
    MedicalSystemEntity::class,
    TopicEntity::class,
    TrackEntity::class,
    StudySessionEntity::class,
    ReviewEntity::class,
    ExamSettingEntity::class,
    SleepEntryEntity::class,
    NapEntity::class,
    NightInterruptionEntity::class,
    ExerciseSessionEntity::class,
    ExercisePromptEntity::class,
    UrgeLogEntity::class,
    LapseReviewEntity::class,
    AvoidanceEntryEntity::class,
    IfThenPlanEntity::class,
    MoodLogEntity::class,
    EnglishTaskEntity::class,
    VocabCardEntity::class,
    WeeklyReviewEntity::class,
    AppSettingEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class CadenceDatabase : RoomDatabase() {
  abstract fun dao(): CadenceDao

  companion object {
    @Volatile
    private var INSTANCE: CadenceDatabase? = null

    fun getInstance(context: Context): CadenceDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: buildEncryptedDatabase(context.applicationContext).also { INSTANCE = it }
      }
    }

    private fun buildEncryptedDatabase(context: Context): CadenceDatabase {
      System.loadLibrary("sqlcipher")
      val passphrase = KeystoreCryptoManager.getOrCreateDatabasePassphrase(context)
      val factory: SupportSQLiteOpenHelper.Factory = SupportOpenHelperFactory(passphrase)
      return Room.databaseBuilder(
        context,
        CadenceDatabase::class.java,
        "cadence_encrypted.db",
      )
        .openHelperFactory(factory)
        .fallbackToDestructiveMigration(false)
        .build()
    }

    fun buildInMemoryForTest(context: Context): CadenceDatabase {
      return Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    }
  }
}
