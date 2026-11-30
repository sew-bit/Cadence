package com.example.data.repository

import android.content.Context
import com.example.data.db.*
import com.example.data.export.BackupManager
import com.example.domain.RevisionScheduler
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CadenceRepository(private val dao: CadenceDao) {

  val systems: Flow<List<MedicalSystemEntity>> = dao.observeSystems()
  val topics: Flow<List<TopicEntity>> = dao.observeTopics()
  val tracks: Flow<List<TrackEntity>> = dao.observeTracks()
  val studySessions: Flow<List<StudySessionEntity>> = dao.observeStudySessions()
  val reviews: Flow<List<ReviewEntity>> = dao.observeReviews()
  val examSetting: Flow<ExamSettingEntity?> = dao.observeExamSetting()
  val sleepEntries: Flow<List<SleepEntryEntity>> = dao.observeSleepEntries()
  val naps: Flow<List<NapEntity>> = dao.observeNaps()
  val nightInterruptions: Flow<List<NightInterruptionEntity>> = dao.observeNightInterruptions()
  val exerciseSessions: Flow<List<ExerciseSessionEntity>> = dao.observeExerciseSessions()
  val exercisePrompts: Flow<List<ExercisePromptEntity>> = dao.observeExercisePrompts()
  val urgeLogs: Flow<List<UrgeLogEntity>> = dao.observeUrgeLogs()
  val lapseReviews: Flow<List<LapseReviewEntity>> = dao.observeLapseReviews()
  val avoidanceEntries: Flow<List<AvoidanceEntryEntity>> = dao.observeAvoidanceEntries()
  val ifThenPlans: Flow<List<IfThenPlanEntity>> = dao.observeIfThenPlans()
  val moodLogs: Flow<List<MoodLogEntity>> = dao.observeMoodLogs()
  val englishTasks: Flow<List<EnglishTaskEntity>> = dao.observeEnglishTasks()
  val vocabCards: Flow<List<VocabCardEntity>> = dao.observeVocabCards()
  val weeklyReviews: Flow<List<WeeklyReviewEntity>> = dao.observeWeeklyReviews()
  val settingsMap: Flow<Map<String, String>> = dao.observeSettings().map { list ->
    list.associate { it.key to it.value }
  }

  suspend fun ensureSeeded(context: Context) {
    SeedLoader.seedIfEmpty(context, dao)
  }

  private fun currentTzOffsetSec(nowMillis: Long = System.currentTimeMillis()): Int =
    ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(nowMillis)).totalSeconds

  // --- Topic Management ---
  suspend fun addTopic(systemId: Long, name: String, tier: Tier, notes: String): Long {
    val topicId = dao.insertTopic(
      TopicEntity(
        systemId = systemId,
        name = name.trim(),
        tier = tier.name,
        status = TopicStatus.NOT_STARTED.name,
        notes = notes.trim(),
      )
    )
    TrackType.entries.forEach { tr ->
      dao.insertTrack(TrackEntity(topicId = topicId, type = tr.name))
    }
    return topicId
  }

  suspend fun updateTopic(topic: TopicEntity) {
    dao.updateTopic(topic.copy(updatedAtMillis = System.currentTimeMillis()))
  }

  suspend fun splitTopic(original: TopicEntity, newNames: List<String>) {
    val cleanNames = newNames.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleanNames.size < 2) return
    updateTopic(original.copy(name = cleanNames.first()))
    cleanNames.drop(1).forEach { name ->
      addTopic(original.systemId, name, Tier.fromString(original.tier), original.notes)
    }
  }

  suspend fun mergeTopics(primary: TopicEntity, secondary: TopicEntity) {
    val mergedNotes = listOf(primary.notes, secondary.notes).filter { it.isNotBlank() }.joinToString(" | ")
    updateTopic(primary.copy(notes = mergedNotes))
    dao.deleteTopic(secondary)
  }

  suspend fun importMasterList(content: String, isCsv: Boolean): Int {
    return if (isCsv) SeedLoader.importMasterCsv(content, dao) else SeedLoader.importSystemsJson(content, dao)
  }

  suspend fun exportMasterListJson(): String {
    val sys = dao.getSystemsOnce()
    val top = dao.getTopicsOnce()
    val tr = top.flatMap { dao.getTracksForTopic(it.id) }
    return SeedLoader.exportMasterListJson(sys, top, tr)
  }

  // --- Study Session & Revision Scheduling ---
  suspend fun logStudySession(
    topicId: Long,
    trackTypes: Set<TrackType>,
    amount: StudyAmount,
    minutes: Int?,
    note: String,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String? {
    val now = System.currentTimeMillis()
    val tzOffset = currentTzOffsetSec(now)
    val todayDay = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate().toEpochDay()
    val topic = dao.getTopicById(topicId) ?: return null

    dao.insertStudySession(
      StudySessionEntity(
        topicId = topicId,
        trackIdsCsv = trackTypes.joinToString(",") { it.name },
        amount = amount.name,
        minutes = minutes,
        note = note.trim(),
        createdAtMillis = now,
        tzOffsetSec = tzOffset,
      )
    )
    dao.putSetting(AppSettingEntity(SettingsKeys.LAST_FOCUSED_SYSTEM_ID, topic.systemId.toString()))

    val updatedNote = if (note.isNotBlank()) {
      if (topic.notes.isBlank()) note.trim() else "${topic.notes}\n• ${note.trim()}"
    } else topic.notes

    var warning: String? = null
    if (topic.status == TopicStatus.NOT_STARTED.name) {
      val updatedTopic = topic.copy(
        status = TopicStatus.FIRST_PASS.name,
        notes = updatedNote,
        updatedAtMillis = now,
      )
      dao.updateTopic(updatedTopic)

      val existingPending = dao.getReviewsOnce().filter { it.doneAtMillis == null }
      val exam = dao.getExamSettingOnce()
      val tierMap = dao.getTopicsOnce().associate { it.id to Tier.fromString(it.tier) }
      val plan = RevisionScheduler.scheduleAfterFirstPass(
        topic = updatedTopic,
        firstPassDay = todayDay,
        amount = amount,
        examDateEpochDay = exam?.examDateEpochDay,
        dailyCapMin = exam?.dailyReviewCapMin ?: 45,
        existingPendingReviews = existingPending,
        topicTierById = tierMap,
        tzOffsetSec = tzOffset,
      )
      dao.insertReviews(plan.reviewsToUpsert)
      warning = plan.warning
    } else if (note.isNotBlank()) {
      dao.updateTopic(topic.copy(notes = updatedNote, updatedAtMillis = now))
    }
    return warning
  }

  suspend fun completeReview(
    review: ReviewEntity,
    rating: ReviewRating,
    updatedGapNote: String?,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String? {
    val now = System.currentTimeMillis()
    val tzOffset = currentTzOffsetSec(now)
    val todayDay = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate().toEpochDay()

    val doneReview = review.copy(doneAtMillis = now, rating = rating.name)
    dao.updateReview(doneReview)

    val topic = dao.getTopicById(review.topicId)
    if (topic != null) {
      val completedCount = dao.getReviewsOnce().count { it.topicId == topic.id && it.doneAtMillis != null }
      val newStatus = TopicStatus.fromReviewCount(completedCount).name
      dao.updateTopic(
        topic.copy(
          status = newStatus,
          notes = updatedGapNote?.trim() ?: topic.notes,
          updatedAtMillis = now,
        )
      )
      val allPending = dao.getReviewsOnce().filter { it.doneAtMillis == null }
      val remainingForTopic = allPending.filter { it.topicId == topic.id }
      val otherPending = allPending.filter { it.topicId != topic.id }
      val exam = dao.getExamSettingOnce()

      val adjustment = RevisionScheduler.applyRatingAndAdjustFuture(
        completedReview = doneReview,
        rating = rating,
        completedDay = todayDay,
        remainingPendingForTopic = remainingForTopic,
        topicTier = Tier.fromString(topic.tier),
        examDateEpochDay = exam?.examDateEpochDay,
        dailyCapMin = exam?.dailyReviewCapMin ?: 45,
        allOtherPendingReviews = otherPending,
        tzOffsetSec = tzOffset,
      )
      if (adjustment.reviewsToUpsert.isNotEmpty()) {
        dao.insertReviews(adjustment.reviewsToUpsert)
      }
      return adjustment.warning
    }
    return null
  }

  suspend fun updateExamSetting(examDateEpochDay: Long?, dailyCapMin: Int) {
    dao.saveExamSetting(ExamSettingEntity(id = 1, examDateEpochDay = examDateEpochDay, dailyReviewCapMin = dailyCapMin))
    val pending = dao.getReviewsOnce().filter { it.doneAtMillis == null }
    val tierMap = dao.getTopicsOnce().associate { it.id to Tier.fromString(it.tier) }
    val todayDay = LocalDate.now().toEpochDay()
    val rebalanced = RevisionScheduler.rebalanceDayLoad(pending, tierMap, dailyCapMin, todayDay, examDateEpochDay)
    if (rebalanced.isNotEmpty()) dao.insertReviews(rebalanced)
  }

  // --- Sleep ---
  suspend fun saveSleepLog(
    dateEpochDay: Long,
    bedtimeMillis: Long,
    wakeTimeMillis: Long,
    sleepOnsetMin: Int?,
    quality: Int,
    interruptions: List<Triple<Long, Int, String?>>,
  ) {
    val now = System.currentTimeMillis()
    val existing = dao.getSleepEntryForDay(dateEpochDay)
    val entryId = dao.insertSleepEntry(
      SleepEntryEntity(
        id = existing?.id ?: 0,
        dateEpochDay = dateEpochDay,
        bedtimeEpochMillis = bedtimeMillis,
        sleepOnsetMin = sleepOnsetMin,
        wakeTimeEpochMillis = wakeTimeMillis,
        quality = quality.coerceIn(1, 5),
        createdAtMillis = now,
        tzOffsetSec = currentTzOffsetSec(now),
      )
    )
    dao.deleteInterruptionsForSleep(entryId)
    interruptions.forEach { (approxTime, mins, reason) ->
      if (mins > 0) {
        dao.insertNightInterruption(
          NightInterruptionEntity(
            sleepEntryId = entryId,
            approxTimeEpochMillis = approxTime,
            minutes = mins,
            reason = reason,
          )
        )
      }
    }
  }

  suspend fun addNap(dateEpochDay: Long, startMillis: Long, durationMinutes: Int) {
    val endMillis = startMillis + durationMinutes * 60_000L
    dao.insertNap(
      NapEntity(
        dateEpochDay = dateEpochDay,
        startEpochMillis = startMillis,
        endEpochMillis = endMillis,
        durationMinutes = durationMinutes.coerceAtLeast(1),
      )
    )
  }

  suspend fun deleteNap(id: Long) = dao.deleteNap(id)

  // --- Exercise ---
  suspend fun logExercise(type: String, minutes: Int?, promptIdToProgress: Long? = null) {
    val now = System.currentTimeMillis()
    val todayDay = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    dao.insertExerciseSession(
      ExerciseSessionEntity(
        dateEpochDay = todayDay,
        type = type,
        minutes = minutes,
        createdAtMillis = now,
        tzOffsetSec = currentTzOffsetSec(now),
      )
    )
    if (promptIdToProgress != null) {
      val prompt = dao.getExercisePromptsOnce().firstOrNull { it.id == promptIdToProgress }
      if (prompt != null) {
        val recentCount = dao.getExerciseSessionsOnce().count { it.dateEpochDay >= todayDay - 6 }
        val newReps = if (recentCount >= 3 && prompt.type in listOf("Pushups", "Squats", "Sit-ups")) {
          prompt.repsCurrent + 1
        } else prompt.repsCurrent
        dao.updateExercisePrompt(prompt.copy(repsCurrent = newReps, lastUsedEpochDay = todayDay))
      }
    }
  }

  // --- Pause (Urge), Lapse, Avoidance, Mood ---
  suspend fun logUrge(before: Int, after: Int?, redirectUsed: String?, passed: String, trigger: String?) {
    val now = System.currentTimeMillis()
    dao.insertUrgeLog(
      UrgeLogEntity(
        tsMillis = now,
        tzOffsetSec = currentTzOffsetSec(now),
        urgeBefore = before,
        urgeAfter = after,
        redirectUsed = redirectUsed,
        passed = passed,
        trigger = trigger,
      )
    )
  }

  suspend fun logLapseReview(ledUpTo: String, trigger: String, changePlan: String, nextIfThen: String) {
    val now = System.currentTimeMillis()
    dao.insertLapseReview(
      LapseReviewEntity(
        tsMillis = now,
        tzOffsetSec = currentTzOffsetSec(now),
        ledUpTo = ledUpTo.trim(),
        trigger = trigger.trim(),
        changePlan = changePlan.trim(),
        nextIfThen = nextIfThen.trim(),
      )
    )
  }

  suspend fun logAvoidance(
    topicId: Long?,
    thought: String,
    feeling: String,
    body: String,
    behavior: String,
    balancedThought: String,
    firstStep: String,
    cue: String?,
    reminderHour: Int?,
    reminderMinute: Int?,
  ) {
    val now = System.currentTimeMillis()
    val ifThenText = if (!cue.isNullOrBlank()) "If $cue, then I will $firstStep" else null
    dao.insertAvoidanceEntry(
      AvoidanceEntryEntity(
        tsMillis = now,
        tzOffsetSec = currentTzOffsetSec(now),
        topicId = topicId,
        thought = thought.trim(),
        feeling = feeling.trim(),
        body = body.trim(),
        behavior = behavior.trim(),
        balancedThought = balancedThought.trim(),
        firstStep = firstStep.trim(),
        ifThen = ifThenText,
      )
    )
    if (!cue.isNullOrBlank() && firstStep.isNotBlank()) {
      dao.insertIfThenPlan(
        IfThenPlanEntity(
          cue = cue.trim(),
          action = firstStep.trim(),
          reminderHour = reminderHour,
          reminderMinute = reminderMinute,
          active = true,
        )
      )
    }
  }

  suspend fun toggleIfThenPlan(plan: IfThenPlanEntity) {
    dao.updateIfThenPlan(plan.copy(active = !plan.active))
  }

  suspend fun logMood(mood: String, urgeLevel: Int?, note: String) {
    val now = System.currentTimeMillis()
    dao.insertMoodLog(
      MoodLogEntity(
        tsMillis = now,
        tzOffsetSec = currentTzOffsetSec(now),
        mood = mood,
        urgeLevel = urgeLevel,
        note = note.trim(),
      )
    )
  }

  // --- English & Weekly Review ---
  suspend fun logEnglishTask(type: String, minutes: Int?, note: String) {
    val now = System.currentTimeMillis()
    val todayDay = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    dao.insertEnglishTask(
      EnglishTaskEntity(
        dateEpochDay = todayDay,
        type = type,
        minutes = minutes,
        note = note.trim(),
        createdAtMillis = now,
      )
    )
  }

  suspend fun addVocabCard(term: String, exampleSentence: String) {
    val todayDay = LocalDate.now().toEpochDay()
    dao.insertVocabCard(
      VocabCardEntity(
        term = term.trim(),
        exampleSentence = exampleSentence.trim(),
        nextDueEpochDay = todayDay,
        intervalDays = 1,
        reviewCount = 0,
      )
    )
  }

  suspend fun reviewVocabCard(card: VocabCardEntity, remembered: Boolean) {
    val todayDay = LocalDate.now().toEpochDay()
    val nextInterval = if (remembered) (card.intervalDays * 2).coerceAtMost(30) else 1
    dao.updateVocabCard(
      card.copy(
        nextDueEpochDay = todayDay + nextInterval,
        intervalDays = nextInterval,
        reviewCount = card.reviewCount + 1,
      )
    )
  }

  suspend fun saveWeeklyReview(
    weekStartEpochDay: Long,
    summaryJson: String,
    worked: String,
    obstacles: String,
    ruleChange: String,
    nextFocus: String,
  ) {
    dao.insertWeeklyReview(
      WeeklyReviewEntity(
        weekStartEpochDay = weekStartEpochDay,
        summaryJson = summaryJson,
        worked = worked.trim(),
        obstacles = obstacles.trim(),
        ruleChange = ruleChange.trim(),
        nextFocus = nextFocus.trim(),
        createdAtMillis = System.currentTimeMillis(),
      )
    )
  }

  // --- Settings & Security ---
  suspend fun setSetting(key: String, value: String) {
    dao.putSetting(AppSettingEntity(key, value))
  }

  suspend fun setPin(pin: String) {
    val salt = KeystoreCryptoManager.generateSaltHex()
    val hash = KeystoreCryptoManager.hashPin(pin, salt)
    dao.putSetting(AppSettingEntity(SettingsKeys.PIN_SALT, salt))
    dao.putSetting(AppSettingEntity(SettingsKeys.PIN_HASH, hash))
  }

  suspend fun clearPin() {
    dao.putSetting(AppSettingEntity(SettingsKeys.PIN_SALT, ""))
    dao.putSetting(AppSettingEntity(SettingsKeys.PIN_HASH, ""))
    dao.putSetting(AppSettingEntity(SettingsKeys.BIOMETRIC_ENABLED, "false"))
  }

  suspend fun verifyPin(pin: String): Boolean {
    val salt = dao.getSettingValue(SettingsKeys.PIN_SALT).orEmpty()
    val hash = dao.getSettingValue(SettingsKeys.PIN_HASH).orEmpty()
    return KeystoreCryptoManager.verifyPin(pin, salt, hash)
  }

  suspend fun exportEncryptedBackup(passphrase: String): ByteArray =
    BackupManager.createEncryptedBackup(dao, passphrase)

  suspend fun restoreEncryptedBackup(bytes: ByteArray, passphrase: String) =
    BackupManager.restoreEncryptedBackup(dao, bytes, passphrase)
}
