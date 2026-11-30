package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class Tier(val label: String) {
  A("A"),
  B("B"),
  C("C");

  companion object {
    fun fromString(value: String): Tier = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) } ?: B
  }
}

enum class TopicStatus(val label: String, val sortOrder: Int) {
  NOT_STARTED("Not started", 0),
  FIRST_PASS("First pass", 1),
  REVISED_1X("Revised 1x", 2),
  REVISED_2X("Revised 2x", 3),
  REVISED_3X("Revised 3x", 4),
  REVISED_4X("Revised 4x", 5);

  companion object {
    fun fromReviewCount(count: Int): TopicStatus = when {
      count <= 0 -> FIRST_PASS
      count == 1 -> REVISED_1X
      count == 2 -> REVISED_2X
      count == 3 -> REVISED_3X
      else -> REVISED_4X
    }
  }
}

enum class TrackType(val label: String) {
  CORE("Core knowledge"),
  APPROACH("Approach"),
  PRACTICAL("Practical / physical");

  companion object {
    fun fromString(value: String): TrackType = when (value.trim().lowercase()) {
      "core", "core knowledge" -> CORE
      "approach" -> APPROACH
      "practical", "practical/physical", "practical / physical" -> PRACTICAL
      else -> CORE
    }
  }
}

enum class StudyAmount(val label: String, val estReviewMinutes: Int) {
  LIGHT("Light", 5),
  MEDIUM("Medium", 10),
  HEAVY("Heavy", 15);

  companion object {
    fun fromString(value: String): StudyAmount = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) } ?: MEDIUM
  }
}

enum class ReviewRating(val label: String) {
  HARD("Hard"),
  OKAY("Okay"),
  EASY("Easy");

  companion object {
    fun fromString(value: String): ReviewRating = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) } ?: OKAY
  }
}

@Entity(tableName = "systems")
data class MedicalSystemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val sortOrder: Int,
)

@Entity(
  tableName = "topics",
  foreignKeys = [
    ForeignKey(
      entity = MedicalSystemEntity::class,
      parentColumns = ["id"],
      childColumns = ["systemId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("systemId")],
)
data class TopicEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val systemId: Long,
  val name: String,
  val tier: String = Tier.B.name,
  val status: String = TopicStatus.NOT_STARTED.name,
  val parked: Boolean = false,
  val notes: String = "",
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "tracks",
  foreignKeys = [
    ForeignKey(
      entity = TopicEntity::class,
      parentColumns = ["id"],
      childColumns = ["topicId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("topicId")],
)
data class TrackEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val topicId: Long,
  val type: String, // CORE, APPROACH, PRACTICAL
)

@Entity(
  tableName = "study_sessions",
  foreignKeys = [
    ForeignKey(
      entity = TopicEntity::class,
      parentColumns = ["id"],
      childColumns = ["topicId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("topicId"), Index("createdAtMillis")],
)
data class StudySessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val topicId: Long,
  val trackIdsCsv: String,
  val amount: String, // LIGHT, MEDIUM, HEAVY
  val minutes: Int?,
  val note: String = "",
  val createdAtMillis: Long,
  val tzOffsetSec: Int,
)

@Entity(
  tableName = "reviews",
  foreignKeys = [
    ForeignKey(
      entity = TopicEntity::class,
      parentColumns = ["id"],
      childColumns = ["topicId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("topicId"), Index("dueDateEpochDay"), Index("doneAtMillis")],
)
data class ReviewEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val topicId: Long,
  val trackId: Long? = null,
  val dueDateEpochDay: Long,
  val doneAtMillis: Long? = null,
  val rating: String? = null, // HARD, OKAY, EASY
  val reviewNo: Int,
  val intervalDays: Int,
  val estimatedMinutes: Int = 10,
  val tzOffsetSec: Int = 10800,
)

@Entity(tableName = "exam_setting")
data class ExamSettingEntity(
  @PrimaryKey val id: Int = 1,
  val examDateEpochDay: Long? = null,
  val dailyReviewCapMin: Int = 45,
)

@Entity(
  tableName = "sleep_entries",
  indices = [Index(value = ["dateEpochDay"], unique = true)],
)
data class SleepEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val dateEpochDay: Long,
  val bedtimeEpochMillis: Long,
  val sleepOnsetMin: Int? = null,
  val wakeTimeEpochMillis: Long,
  val quality: Int, // 1..5
  val createdAtMillis: Long,
  val tzOffsetSec: Int,
)

@Entity(
  tableName = "naps",
  indices = [Index("dateEpochDay")],
)
data class NapEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val dateEpochDay: Long,
  val startEpochMillis: Long,
  val endEpochMillis: Long?,
  val durationMinutes: Int,
)

@Entity(
  tableName = "night_interruptions",
  foreignKeys = [
    ForeignKey(
      entity = SleepEntryEntity::class,
      parentColumns = ["id"],
      childColumns = ["sleepEntryId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("sleepEntryId")],
)
data class NightInterruptionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val sleepEntryId: Long,
  val approxTimeEpochMillis: Long,
  val minutes: Int,
  val reason: String? = null,
)

@Entity(
  tableName = "exercise_sessions",
  indices = [Index("dateEpochDay")],
)
data class ExerciseSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val dateEpochDay: Long,
  val type: String,
  val minutes: Int?,
  val createdAtMillis: Long,
  val tzOffsetSec: Int,
)

@Entity(tableName = "exercise_prompts")
data class ExercisePromptEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val text: String,
  val type: String,
  val repsBase: Int,
  val repsCurrent: Int,
  val lastUsedEpochDay: Long? = null,
)

// Neutral naming per specification: urge_logs
@Entity(
  tableName = "urge_logs",
  indices = [Index("tsMillis")],
)
data class UrgeLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val tsMillis: Long,
  val tzOffsetSec: Int,
  val urgeBefore: Int,
  val urgeAfter: Int? = null,
  val redirectUsed: String? = null,
  val passed: String, // yes, partly, no
  val trigger: String? = null,
)

@Entity(
  tableName = "lapse_reviews",
  indices = [Index("tsMillis")],
)
data class LapseReviewEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val tsMillis: Long,
  val tzOffsetSec: Int,
  val ledUpTo: String,
  val trigger: String,
  val changePlan: String,
  val nextIfThen: String,
)

@Entity(
  tableName = "avoidance_entries",
  indices = [Index("tsMillis")],
)
data class AvoidanceEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val tsMillis: Long,
  val tzOffsetSec: Int,
  val topicId: Long? = null,
  val thought: String,
  val feeling: String,
  val body: String,
  val behavior: String,
  val balancedThought: String,
  val firstStep: String,
  val ifThen: String? = null,
)

@Entity(tableName = "if_then_plans")
data class IfThenPlanEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val cue: String,
  val action: String,
  val reminderHour: Int? = null,
  val reminderMinute: Int? = null,
  val active: Boolean = true,
)

@Entity(
  tableName = "mood_logs",
  indices = [Index("tsMillis")],
)
data class MoodLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val tsMillis: Long,
  val tzOffsetSec: Int,
  val mood: String, // low, okay, good, stressed
  val urgeLevel: Int? = null,
  val note: String = "",
)

@Entity(
  tableName = "english_tasks",
  indices = [Index("dateEpochDay")],
)
data class EnglishTaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val dateEpochDay: Long,
  val type: String, // speaking, listening, weekly_talk, paragraph
  val minutes: Int? = null,
  val note: String = "",
  val createdAtMillis: Long,
)

@Entity(
  tableName = "vocab_cards",
  indices = [Index("nextDueEpochDay")],
)
data class VocabCardEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val term: String,
  val exampleSentence: String,
  val nextDueEpochDay: Long,
  val intervalDays: Int = 1,
  val reviewCount: Int = 0,
)

@Entity(
  tableName = "weekly_reviews",
  indices = [Index("weekStartEpochDay")],
)
data class WeeklyReviewEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val weekStartEpochDay: Long,
  val summaryJson: String,
  val worked: String,
  val obstacles: String,
  val ruleChange: String,
  val nextFocus: String,
  val createdAtMillis: Long,
)

@Entity(tableName = "settings")
data class AppSettingEntity(
  @PrimaryKey val key: String,
  val value: String,
)
