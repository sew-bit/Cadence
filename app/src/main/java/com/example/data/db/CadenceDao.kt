package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CadenceDao {
  // --- Systems & Topics ---
  @Query("SELECT * FROM systems ORDER BY sortOrder ASC")
  fun observeSystems(): Flow<List<MedicalSystemEntity>>

  @Query("SELECT * FROM systems ORDER BY sortOrder ASC")
  suspend fun getSystemsOnce(): List<MedicalSystemEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSystem(system: MedicalSystemEntity): Long

  @Query("SELECT COUNT(*) FROM systems")
  suspend fun countSystems(): Int

  @Query("SELECT * FROM topics ORDER BY tier ASC, name ASC")
  fun observeTopics(): Flow<List<TopicEntity>>

  @Query("SELECT * FROM topics ORDER BY tier ASC, name ASC")
  suspend fun getTopicsOnce(): List<TopicEntity>

  @Query("SELECT * FROM topics WHERE id = :topicId")
  suspend fun getTopicById(topicId: Long): TopicEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTopic(topic: TopicEntity): Long

  @Update
  suspend fun updateTopic(topic: TopicEntity)

  @Delete
  suspend fun deleteTopic(topic: TopicEntity)

  @Query("SELECT * FROM tracks")
  fun observeTracks(): Flow<List<TrackEntity>>

  @Query("SELECT * FROM tracks WHERE topicId = :topicId")
  suspend fun getTracksForTopic(topicId: Long): List<TrackEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTrack(track: TrackEntity): Long

  // --- Study Sessions & Reviews ---
  @Query("SELECT * FROM study_sessions ORDER BY createdAtMillis DESC")
  fun observeStudySessions(): Flow<List<StudySessionEntity>>

  @Query("SELECT * FROM study_sessions ORDER BY createdAtMillis DESC")
  suspend fun getStudySessionsOnce(): List<StudySessionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStudySession(session: StudySessionEntity): Long

  @Query("SELECT * FROM reviews ORDER BY dueDateEpochDay ASC, id ASC")
  fun observeReviews(): Flow<List<ReviewEntity>>

  @Query("SELECT * FROM reviews ORDER BY dueDateEpochDay ASC, id ASC")
  suspend fun getReviewsOnce(): List<ReviewEntity>

  @Query("SELECT * FROM reviews WHERE topicId = :topicId AND doneAtMillis IS NULL")
  suspend fun getPendingReviewsForTopic(topicId: Long): List<ReviewEntity>

  @Query("SELECT * FROM reviews WHERE doneAtMillis IS NULL AND dueDateEpochDay <= :day")
  suspend fun getDueReviewsUpTo(day: Long): List<ReviewEntity>

  @Query("SELECT * FROM reviews WHERE doneAtMillis IS NULL AND dueDateEpochDay = :day")
  suspend fun getDueReviewsOn(day: Long): List<ReviewEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReview(review: ReviewEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReviews(reviews: List<ReviewEntity>)

  @Update
  suspend fun updateReview(review: ReviewEntity)

  @Query("DELETE FROM reviews WHERE id = :id")
  suspend fun deleteReviewById(id: Long)

  @Query("SELECT * FROM exam_setting WHERE id = 1")
  fun observeExamSetting(): Flow<ExamSettingEntity?>

  @Query("SELECT * FROM exam_setting WHERE id = 1")
  suspend fun getExamSettingOnce(): ExamSettingEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun saveExamSetting(setting: ExamSettingEntity)

  // --- Sleep, Naps, Interruptions ---
  @Query("SELECT * FROM sleep_entries ORDER BY dateEpochDay DESC")
  fun observeSleepEntries(): Flow<List<SleepEntryEntity>>

  @Query("SELECT * FROM sleep_entries ORDER BY dateEpochDay DESC")
  suspend fun getSleepEntriesOnce(): List<SleepEntryEntity>

  @Query("SELECT * FROM sleep_entries WHERE dateEpochDay = :day LIMIT 1")
  suspend fun getSleepEntryForDay(day: Long): SleepEntryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSleepEntry(entry: SleepEntryEntity): Long

  @Query("SELECT * FROM naps ORDER BY startEpochMillis DESC")
  fun observeNaps(): Flow<List<NapEntity>>

  @Query("SELECT * FROM naps ORDER BY startEpochMillis DESC")
  suspend fun getNapsOnce(): List<NapEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNap(nap: NapEntity): Long

  @Query("DELETE FROM naps WHERE id = :id")
  suspend fun deleteNap(id: Long)

  @Query("SELECT * FROM night_interruptions ORDER BY approxTimeEpochMillis ASC")
  fun observeNightInterruptions(): Flow<List<NightInterruptionEntity>>

  @Query("SELECT * FROM night_interruptions ORDER BY approxTimeEpochMillis ASC")
  suspend fun getNightInterruptionsOnce(): List<NightInterruptionEntity>

  @Query("SELECT * FROM night_interruptions WHERE sleepEntryId = :sleepEntryId")
  suspend fun getInterruptionsForSleep(sleepEntryId: Long): List<NightInterruptionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNightInterruption(interruption: NightInterruptionEntity): Long

  @Query("DELETE FROM night_interruptions WHERE sleepEntryId = :sleepEntryId")
  suspend fun deleteInterruptionsForSleep(sleepEntryId: Long)

  // --- Exercise ---
  @Query("SELECT * FROM exercise_sessions ORDER BY createdAtMillis DESC")
  fun observeExerciseSessions(): Flow<List<ExerciseSessionEntity>>

  @Query("SELECT * FROM exercise_sessions ORDER BY createdAtMillis DESC")
  suspend fun getExerciseSessionsOnce(): List<ExerciseSessionEntity>

  @Query("SELECT COUNT(*) FROM exercise_sessions WHERE dateEpochDay = :day")
  suspend fun countExerciseOnDay(day: Long): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExerciseSession(session: ExerciseSessionEntity): Long

  @Query("SELECT * FROM exercise_prompts ORDER BY id ASC")
  fun observeExercisePrompts(): Flow<List<ExercisePromptEntity>>

  @Query("SELECT * FROM exercise_prompts ORDER BY id ASC")
  suspend fun getExercisePromptsOnce(): List<ExercisePromptEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExercisePrompts(prompts: List<ExercisePromptEntity>)

  @Update
  suspend fun updateExercisePrompt(prompt: ExercisePromptEntity)

  // --- Pause (urge_logs), Lapse Reviews, Avoidance, If-Then, Mood ---
  @Query("SELECT * FROM urge_logs ORDER BY tsMillis DESC")
  fun observeUrgeLogs(): Flow<List<UrgeLogEntity>>

  @Query("SELECT * FROM urge_logs ORDER BY tsMillis DESC")
  suspend fun getUrgeLogsOnce(): List<UrgeLogEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertUrgeLog(log: UrgeLogEntity): Long

  @Query("SELECT * FROM lapse_reviews ORDER BY tsMillis DESC")
  fun observeLapseReviews(): Flow<List<LapseReviewEntity>>

  @Query("SELECT * FROM lapse_reviews ORDER BY tsMillis DESC")
  suspend fun getLapseReviewsOnce(): List<LapseReviewEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLapseReview(review: LapseReviewEntity): Long

  @Query("SELECT * FROM avoidance_entries ORDER BY tsMillis DESC")
  fun observeAvoidanceEntries(): Flow<List<AvoidanceEntryEntity>>

  @Query("SELECT * FROM avoidance_entries ORDER BY tsMillis DESC")
  suspend fun getAvoidanceEntriesOnce(): List<AvoidanceEntryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAvoidanceEntry(entry: AvoidanceEntryEntity): Long

  @Query("SELECT * FROM if_then_plans ORDER BY id DESC")
  fun observeIfThenPlans(): Flow<List<IfThenPlanEntity>>

  @Query("SELECT * FROM if_then_plans WHERE active = 1")
  suspend fun getActiveIfThenPlansOnce(): List<IfThenPlanEntity>

  @Query("SELECT * FROM if_then_plans")
  suspend fun getAllIfThenPlansOnce(): List<IfThenPlanEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertIfThenPlan(plan: IfThenPlanEntity): Long

  @Update
  suspend fun updateIfThenPlan(plan: IfThenPlanEntity)

  @Query("SELECT * FROM mood_logs ORDER BY tsMillis DESC")
  fun observeMoodLogs(): Flow<List<MoodLogEntity>>

  @Query("SELECT * FROM mood_logs ORDER BY tsMillis DESC")
  suspend fun getMoodLogsOnce(): List<MoodLogEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMoodLog(log: MoodLogEntity): Long

  // --- English & Weekly Review ---
  @Query("SELECT * FROM english_tasks ORDER BY createdAtMillis DESC")
  fun observeEnglishTasks(): Flow<List<EnglishTaskEntity>>

  @Query("SELECT * FROM english_tasks ORDER BY createdAtMillis DESC")
  suspend fun getEnglishTasksOnce(): List<EnglishTaskEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEnglishTask(task: EnglishTaskEntity): Long

  @Query("SELECT * FROM vocab_cards ORDER BY nextDueEpochDay ASC, id ASC")
  fun observeVocabCards(): Flow<List<VocabCardEntity>>

  @Query("SELECT * FROM vocab_cards ORDER BY nextDueEpochDay ASC, id ASC")
  suspend fun getVocabCardsOnce(): List<VocabCardEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVocabCard(card: VocabCardEntity): Long

  @Update
  suspend fun updateVocabCard(card: VocabCardEntity)

  @Query("SELECT * FROM weekly_reviews ORDER BY weekStartEpochDay DESC")
  fun observeWeeklyReviews(): Flow<List<WeeklyReviewEntity>>

  @Query("SELECT * FROM weekly_reviews ORDER BY weekStartEpochDay DESC")
  suspend fun getWeeklyReviewsOnce(): List<WeeklyReviewEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertWeeklyReview(review: WeeklyReviewEntity): Long

  // --- Settings ---
  @Query("SELECT * FROM settings")
  fun observeSettings(): Flow<List<AppSettingEntity>>

  @Query("SELECT * FROM settings")
  suspend fun getSettingsOnce(): List<AppSettingEntity>

  @Query("SELECT value FROM settings WHERE key = :key LIMIT 1")
  suspend fun getSettingValue(key: String): String?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun putSetting(setting: AppSettingEntity)

  // --- Clear for Backup Restore ---
  @Query("DELETE FROM systems") suspend fun clearSystems()
  @Query("DELETE FROM topics") suspend fun clearTopics()
  @Query("DELETE FROM tracks") suspend fun clearTracks()
  @Query("DELETE FROM study_sessions") suspend fun clearStudySessions()
  @Query("DELETE FROM reviews") suspend fun clearReviews()
  @Query("DELETE FROM exam_setting") suspend fun clearExamSetting()
  @Query("DELETE FROM sleep_entries") suspend fun clearSleepEntries()
  @Query("DELETE FROM naps") suspend fun clearNaps()
  @Query("DELETE FROM night_interruptions") suspend fun clearNightInterruptions()
  @Query("DELETE FROM exercise_sessions") suspend fun clearExerciseSessions()
  @Query("DELETE FROM exercise_prompts") suspend fun clearExercisePrompts()
  @Query("DELETE FROM urge_logs") suspend fun clearUrgeLogs()
  @Query("DELETE FROM lapse_reviews") suspend fun clearLapseReviews()
  @Query("DELETE FROM avoidance_entries") suspend fun clearAvoidanceEntries()
  @Query("DELETE FROM if_then_plans") suspend fun clearIfThenPlans()
  @Query("DELETE FROM mood_logs") suspend fun clearMoodLogs()
  @Query("DELETE FROM english_tasks") suspend fun clearEnglishTasks()
  @Query("DELETE FROM vocab_cards") suspend fun clearVocabCards()
  @Query("DELETE FROM weekly_reviews") suspend fun clearWeeklyReviews()
  @Query("DELETE FROM settings") suspend fun clearSettings()
}
