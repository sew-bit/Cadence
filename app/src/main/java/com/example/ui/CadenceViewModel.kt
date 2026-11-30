package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CadenceApplication
import com.example.data.db.*
import com.example.data.repository.CadenceRepository
import com.example.domain.InsightsEngine
import com.example.domain.SleepCalculator
import com.example.domain.StudyAnalytics
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

enum class TimeOfDayBucket { MORNING, DAYTIME, EVENING }

sealed interface ActiveSheet {
  data object None : ActiveSheet
  data object MasterList : ActiveSheet
  data class StudyLog(val preselectedTopicId: Long? = null) : ActiveSheet
  data class Revision(val reviewId: Long? = null) : ActiveSheet
  data object SleepLog : ActiveSheet
  data object Exercise : ActiveSheet
  data object Pause : ActiveSheet
  data object LapseReview : ActiveSheet
  data class Avoidance(val topicId: Long? = null) : ActiveSheet
  data object ProgressAndInsights : ActiveSheet
  data object English : ActiveSheet
  data object WeeklyReview : ActiveSheet
  data object Settings : ActiveSheet
}

data class PriorityItem(
  val id: String,
  val title: String,
  val subtitle: String,
  val completed: Boolean,
  val targetSheet: ActiveSheet,
)

data class DayStripDot(
  val date: LocalDate,
  val doneCount: Int,
  val totalCount: Int,
  val isToday: Boolean,
)

data class CadenceUiState(
  val isLoaded: Boolean = false,
  val today: LocalDate = LocalDate.now(),
  val phase: Int = 2,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val isPinConfigured: Boolean = false,
  val isLocked: Boolean = false,
  val biometricEnabled: Boolean = false,
  val screenPrivacySecure: Boolean = false,
  val timeOfDayBucket: TimeOfDayBucket = TimeOfDayBucket.DAYTIME,
  val systems: List<MedicalSystemEntity> = emptyList(),
  val topics: List<TopicEntity> = emptyList(),
  val tracks: List<TrackEntity> = emptyList(),
  val studySessions: List<StudySessionEntity> = emptyList(),
  val allReviews: List<ReviewEntity> = emptyList(),
  val dueTodayReviews: List<ReviewEntity> = emptyList(),
  val tomorrowReviews: List<ReviewEntity> = emptyList(),
  val examSetting: ExamSettingEntity = ExamSettingEntity(),
  val sleepEntries: List<SleepEntryEntity> = emptyList(),
  val naps: List<NapEntity> = emptyList(),
  val nightInterruptions: List<NightInterruptionEntity> = emptyList(),
  val sleepStats: SleepCalculator.SleepStats = SleepCalculator.SleepStats(null, null, null, null, null, null, 0),
  val todaySleepLogged: Boolean = false,
  val exerciseSessions: List<ExerciseSessionEntity> = emptyList(),
  val exercisePrompts: List<ExercisePromptEntity> = emptyList(),
  val todayExerciseLogged: Boolean = false,
  val weeklyExerciseCount: Int = 0,
  val weeklyExerciseMinutes: Int = 0,
  val urgeLogs: List<UrgeLogEntity> = emptyList(),
  val lapseReviews: List<LapseReviewEntity> = emptyList(),
  val avoidanceEntries: List<AvoidanceEntryEntity> = emptyList(),
  val ifThenPlans: List<IfThenPlanEntity> = emptyList(),
  val moodLogs: List<MoodLogEntity> = emptyList(),
  val englishTasks: List<EnglishTaskEntity> = emptyList(),
  val vocabCards: List<VocabCardEntity> = emptyList(),
  val weeklyReviews: List<WeeklyReviewEntity> = emptyList(),
  val settings: Map<String, String> = emptyMap(),
  val nextBestTopic: TopicEntity? = null,
  val untouchedATierCount: Int = 0,
  val studyProgress: StudyAnalytics.StudyProgressSummary? = null,
  val behaviorInsights: InsightsEngine.BehaviorInsights? = null,
  val priorities: List<PriorityItem> = emptyList(),
  val weekStrip: List<DayStripDot> = emptyList(),
  val wakeTimeMin: Int = 6 * 60 + 30,
  val bedtimeTargetMin: Int = 22 * 60 + 30,
  val quietStartMin: Int = 22 * 60 + 30,
  val notifDailyCap: Int = 5,
  val activeSheet: ActiveSheet = ActiveSheet.None,
  val focusTimerRunning: Boolean = false,
  val focusElapsedSeconds: Int = 0,
  val focusTopicId: Long? = null,
  val focus90MinDismissed: Boolean = false,
  val pauseTimerRunning: Boolean = false,
  val pauseRemainingSeconds: Int = 600,
  val exerciseTimerRunning: Boolean = false,
  val exerciseRemainingSeconds: Int = 600,
  val snackbarMessage: String? = null,
)

class CadenceViewModel(application: Application) : AndroidViewModel(application) {
  private val repo: CadenceRepository = (application as CadenceApplication).repository

  private val activeSheetFlow = MutableStateFlow<ActiveSheet>(ActiveSheet.None)
  private val unlockedInSessionFlow = MutableStateFlow(false)
  private val focusStateFlow = MutableStateFlow(Triple(false, 0, null as Long?))
  private val focus90DismissedFlow = MutableStateFlow(false)
  private val pauseTimerFlow = MutableStateFlow(Pair(false, 600))
  private val exerciseTimerFlow = MutableStateFlow(Pair(false, 600))
  private val snackbarFlow = MutableStateFlow<String?>(null)

  private var focusJob: Job? = null
  private var pauseJob: Job? = null
  private var exerciseJob: Job? = null

  private val baseDataFlow = combine(
    repo.systems,
    repo.topics,
    repo.tracks,
    repo.studySessions,
    repo.reviews,
  ) { sys, top, tr, ss, rev ->
    BaseStudyBundle(sys, top, tr, ss, rev)
  }

  private val sleepAndExerciseFlow = combine(
    repo.examSetting,
    repo.sleepEntries,
    repo.naps,
    repo.nightInterruptions,
    repo.exerciseSessions,
    repo.exercisePrompts,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    SleepExBundle(
      examSetting = arr[0] as ExamSettingEntity? ?: ExamSettingEntity(),
      sleepEntries = arr[1] as List<SleepEntryEntity>,
      naps = arr[2] as List<NapEntity>,
      interruptions = arr[3] as List<NightInterruptionEntity>,
      exerciseSessions = arr[4] as List<ExerciseSessionEntity>,
      exercisePrompts = arr[5] as List<ExercisePromptEntity>,
    )
  }

  private val behaviorFlow = combine(
    repo.urgeLogs,
    repo.lapseReviews,
    repo.avoidanceEntries,
    repo.ifThenPlans,
    repo.moodLogs,
  ) { urge, lapse, avoid, plans, mood ->
    BehaviorBundle(urge, lapse, avoid, plans, mood)
  }

  private val extraFlow = combine(
    repo.englishTasks,
    repo.vocabCards,
    repo.weeklyReviews,
    repo.settingsMap,
  ) { eng, vocab, weekly, settings ->
    ExtraBundle(eng, vocab, weekly, settings)
  }

  private val uiControlFlow = combine(
    activeSheetFlow,
    unlockedInSessionFlow,
    focusStateFlow,
    focus90DismissedFlow,
    pauseTimerFlow,
    exerciseTimerFlow,
    snackbarFlow,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    UiControlBundle(
      activeSheet = arr[0] as ActiveSheet,
      unlockedInSession = arr[1] as Boolean,
      focusState = arr[2] as Triple<Boolean, Int, Long?>,
      focus90Dismissed = arr[3] as Boolean,
      pauseTimer = arr[4] as Pair<Boolean, Int>,
      exerciseTimer = arr[5] as Pair<Boolean, Int>,
      snackbar = arr[6] as String?,
    )
  }

  val uiState: StateFlow<CadenceUiState> = combine(
    baseDataFlow,
    sleepAndExerciseFlow,
    behaviorFlow,
    extraFlow,
    uiControlFlow,
  ) { study, sleepEx, beh, extra, ctrl ->
    buildUiState(study, sleepEx, beh, extra, ctrl)
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = CadenceUiState(),
  )

  private fun buildUiState(
    study: BaseStudyBundle,
    sleepEx: SleepExBundle,
    beh: BehaviorBundle,
    extra: ExtraBundle,
    ctrl: UiControlBundle,
  ): CadenceUiState {
    val zoneId = ZoneId.systemDefault()
    val nowMillis = System.currentTimeMillis()
    val today = LocalDate.now(zoneId)
    val todayDay = today.toEpochDay()
    val settings = extra.settings

    val wakeMin = settings[SettingsKeys.WAKE_TIME_MIN]?.toIntOrNull() ?: (6 * 60 + 30)
    val bedtimeMin = settings[SettingsKeys.BEDTIME_TARGET_MIN]?.toIntOrNull() ?: (22 * 60 + 30)
    val quietMin = settings[SettingsKeys.QUIET_START_MIN]?.toIntOrNull() ?: (22 * 60 + 30)
    val notifCap = settings[SettingsKeys.NOTIF_DAILY_CAP]?.toIntOrNull() ?: 5
    val phase = (settings[SettingsKeys.CURRENT_PHASE]?.toIntOrNull() ?: 2).coerceIn(1, 4)
    val themeMode = runCatching {
      ThemeMode.valueOf(settings[SettingsKeys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
    }.getOrDefault(ThemeMode.SYSTEM)

    val pinConfigured = !settings[SettingsKeys.PIN_HASH].isNullOrEmpty()
    val isLocked = pinConfigured && !ctrl.unlockedInSession
    val biometricEnabled = settings[SettingsKeys.BIOMETRIC_ENABLED]?.toBoolean() ?: false
    val screenPrivacySecure = settings[SettingsKeys.SCREEN_PRIVACY_SECURE]?.toBooleanStrictOrNull()
      ?: !isRunningOnEmulator()

    val nowTime = LocalTime.now(zoneId)
    val nowMin = nowTime.hour * 60 + nowTime.minute
    val timeOfDayBucket = when {
      nowMin in (wakeMin - 60).coerceAtLeast(0) until 11 * 60 + 30 -> TimeOfDayBucket.MORNING
      nowMin >= (bedtimeMin - 90) || nowMin < 4 * 60 -> TimeOfDayBucket.EVENING
      else -> TimeOfDayBucket.DAYTIME
    }

    val dueToday = study.reviews.filter { it.doneAtMillis == null && it.dueDateEpochDay <= todayDay }
    val tomorrow = study.reviews.filter { it.doneAtMillis == null && it.dueDateEpochDay == todayDay + 1L }

    val sleepStats = SleepCalculator.computeStats(
      entries = sleepEx.sleepEntries,
      interruptions = sleepEx.interruptions,
      naps = sleepEx.naps,
      todayEpochDay = todayDay,
      zoneId = zoneId,
    )
    val todaySleepEntry = sleepEx.sleepEntries.firstOrNull { it.dateEpochDay == todayDay }
    val todaySleepLogged = todaySleepEntry != null
    val todayWokeOnTime = todaySleepEntry?.let { entry ->
      val wakeLocalMin = SleepCalculator.epochMillisToMinutesFromMidnight(entry.wakeTimeEpochMillis, zoneId, false)
      abs(wakeLocalMin - wakeMin) <= 30
    } ?: false

    val todayStudyDone = study.sessions.any {
      Instant.ofEpochMilli(it.createdAtMillis).atZone(zoneId).toLocalDate().toEpochDay() == todayDay
    }
    val todayExerciseDone = sleepEx.exerciseSessions.any { it.dateEpochDay == todayDay }
    val todayEnglishDone = extra.englishTasks.any { it.dateEpochDay == todayDay }

    val weekAgoDay = todayDay - 6L
    val weeklyExSessions = sleepEx.exerciseSessions.filter { it.dateEpochDay in weekAgoDay..todayDay }
    val weeklyExCount = weeklyExSessions.size
    val weeklyExMins = weeklyExSessions.sumOf { it.minutes ?: 10 }

    val recentSystemId = settings[SettingsKeys.LAST_FOCUSED_SYSTEM_ID]?.toLongOrNull()
    val nextBest = StudyAnalytics.nextBestTopic(study.topics, study.systems, recentSystemId)
    val untouchedA = StudyAnalytics.untouchedATierCount(study.topics)
    val studyProgress = StudyAnalytics.computeProgress(
      systems = study.systems,
      topics = study.topics,
      sessions = study.sessions,
      reviews = study.reviews,
      today = today,
      zoneId = zoneId,
    )

    val insights = InsightsEngine.compute(
      urgeLogs = beh.urgeLogs,
      lapseReviews = beh.lapseReviews,
      avoidanceEntries = beh.avoidanceEntries,
      moodLogs = beh.moodLogs,
      sleepEntries = sleepEx.sleepEntries,
      nowMillis = nowMillis,
      todayEpochDay = todayDay,
      zoneId = zoneId,
    )

    val priorities = buildList {
      add(
        PriorityItem(
          id = "wake_sleep",
          title = if (todaySleepLogged) "Sleep logged" else "Wake & log sleep",
          subtitle = if (todayWokeOnTime) "Within target wake window" else "Target ${formatMin(wakeMin)}",
          completed = todaySleepLogged,
          targetSheet = ActiveSheet.SleepLog,
        )
      )
      add(
        PriorityItem(
          id = "focus_block",
          title = if (dueToday.isNotEmpty() && phase >= 2) "Clear ${dueToday.size} due review(s)" else "One focus block",
          subtitle = if (todayStudyDone) "Logged today" else nextBest?.name ?: "Pick any high-yield topic",
          completed = todayStudyDone || (phase >= 2 && dueToday.isEmpty() && study.reviews.any {
            it.doneAtMillis != null && Instant.ofEpochMilli(it.doneAtMillis).atZone(zoneId).toLocalDate().toEpochDay() == todayDay
          }),
          targetSheet = if (dueToday.isNotEmpty() && phase >= 2) ActiveSheet.Revision(dueToday.first().id) else ActiveSheet.StudyLog(nextBest?.id),
        )
      )
      add(
        PriorityItem(
          id = "move_10",
          title = "Move 10 minutes",
          subtitle = if (todayExerciseDone) "Movement logged today" else "Morning or break micro-session",
          completed = todayExerciseDone,
          targetSheet = ActiveSheet.Exercise,
        )
      )
      if (phase >= 4) {
        add(
          PriorityItem(
            id = "english_task",
            title = "15-min English practice",
            subtitle = if (todayEnglishDone) "Completed today" else "Speaking, listening, or vocab cards",
            completed = todayEnglishDone,
            targetSheet = ActiveSheet.English,
          )
        )
      }
    }

    val weekStrip = (6L downTo 0L).map { offset ->
      val d = today.minusDays(offset)
      val dayEpoch = d.toEpochDay()
      var count = 0
      if (sleepEx.sleepEntries.any { it.dateEpochDay == dayEpoch }) count++
      val studied = study.sessions.any {
        Instant.ofEpochMilli(it.createdAtMillis).atZone(zoneId).toLocalDate().toEpochDay() == dayEpoch
      } || study.reviews.any {
        it.doneAtMillis != null && Instant.ofEpochMilli(it.doneAtMillis).atZone(zoneId).toLocalDate().toEpochDay() == dayEpoch
      }
      if (studied) count++
      if (sleepEx.exerciseSessions.any { it.dateEpochDay == dayEpoch }) count++
      val total = if (phase >= 4) 4 else 3
      if (phase >= 4 && extra.englishTasks.any { it.dateEpochDay == dayEpoch }) count++
      DayStripDot(date = d, doneCount = count, totalCount = total, isToday = dayEpoch == todayDay)
    }

    return CadenceUiState(
      isLoaded = settings.isNotEmpty() || study.systems.isNotEmpty(),
      today = today,
      phase = phase,
      themeMode = themeMode,
      isPinConfigured = pinConfigured,
      isLocked = isLocked,
      biometricEnabled = biometricEnabled,
      screenPrivacySecure = screenPrivacySecure,
      timeOfDayBucket = timeOfDayBucket,
      systems = study.systems,
      topics = study.topics,
      tracks = study.tracks,
      studySessions = study.sessions,
      allReviews = study.reviews,
      dueTodayReviews = dueToday,
      tomorrowReviews = tomorrow,
      examSetting = sleepEx.examSetting,
      sleepEntries = sleepEx.sleepEntries,
      naps = sleepEx.naps,
      nightInterruptions = sleepEx.interruptions,
      sleepStats = sleepStats,
      todaySleepLogged = todaySleepLogged,
      exerciseSessions = sleepEx.exerciseSessions,
      exercisePrompts = sleepEx.exercisePrompts,
      todayExerciseLogged = todayExerciseDone,
      weeklyExerciseCount = weeklyExCount,
      weeklyExerciseMinutes = weeklyExMins,
      urgeLogs = beh.urgeLogs,
      lapseReviews = beh.lapseReviews,
      avoidanceEntries = beh.avoidanceEntries,
      ifThenPlans = beh.ifThenPlans,
      moodLogs = beh.moodLogs,
      englishTasks = extra.englishTasks,
      vocabCards = extra.vocabCards,
      weeklyReviews = extra.weeklyReviews,
      settings = settings,
      nextBestTopic = nextBest,
      untouchedATierCount = untouchedA,
      studyProgress = studyProgress,
      behaviorInsights = insights,
      priorities = priorities,
      weekStrip = weekStrip,
      wakeTimeMin = wakeMin,
      bedtimeTargetMin = bedtimeMin,
      quietStartMin = quietMin,
      notifDailyCap = notifCap,
      activeSheet = ctrl.activeSheet,
      focusTimerRunning = ctrl.focusState.first,
      focusElapsedSeconds = ctrl.focusState.second,
      focusTopicId = ctrl.focusState.third,
      focus90MinDismissed = ctrl.focus90Dismissed,
      pauseTimerRunning = ctrl.pauseTimer.first,
      pauseRemainingSeconds = ctrl.pauseTimer.second,
      exerciseTimerRunning = ctrl.exerciseTimer.first,
      exerciseRemainingSeconds = ctrl.exerciseTimer.second,
      snackbarMessage = ctrl.snackbar,
    )
  }

  // --- Navigation / Sheet ---
  fun openSheet(sheet: ActiveSheet) {
    activeSheetFlow.value = sheet
  }

  fun closeSheet() {
    activeSheetFlow.value = ActiveSheet.None
  }

  fun clearSnackbar() {
    snackbarFlow.value = null
  }

  fun showMessage(msg: String) {
    snackbarFlow.value = msg
  }

  // --- Security / Lock ---
  fun unlockWithPin(pin: String, onResult: (Boolean) -> Unit) {
    viewModelScope.launch {
      val ok = repo.verifyPin(pin)
      if (ok) unlockedInSessionFlow.value = true
      onResult(ok)
    }
  }

  fun unlockWithBiometric() {
    unlockedInSessionFlow.value = true
  }

  fun lockNow() {
    if (uiState.value.isPinConfigured) {
      unlockedInSessionFlow.value = false
    }
  }

  fun setPin(pin: String) {
    viewModelScope.launch {
      repo.setPin(pin)
      unlockedInSessionFlow.value = true
      snackbarFlow.value = "Launch PIN enabled."
    }
  }

  fun removePin() {
    viewModelScope.launch {
      repo.clearPin()
      unlockedInSessionFlow.value = true
      snackbarFlow.value = "Launch PIN removed."
    }
  }

  fun setBiometricEnabled(enabled: Boolean) {
    viewModelScope.launch {
      repo.setSetting(SettingsKeys.BIOMETRIC_ENABLED, enabled.toString())
    }
  }

  // --- Focus Timer ---
  fun startOrToggleFocusTimer(topicId: Long?) {
    val (running, elapsed, currentTopic) = focusStateFlow.value
    if (running) {
      focusJob?.cancel()
      focusStateFlow.value = Triple(false, elapsed, currentTopic ?: topicId)
    } else {
      val effectiveTopic = topicId ?: currentTopic ?: uiState.value.nextBestTopic?.id
      focusStateFlow.value = Triple(true, elapsed, effectiveTopic)
      focusJob?.cancel()
      focusJob = viewModelScope.launch {
        while (true) {
          delay(1000)
          val cur = focusStateFlow.value
          if (!cur.first) break
          focusStateFlow.value = cur.copy(second = cur.second + 1)
        }
      }
    }
  }

  fun resetFocusTimer() {
    focusJob?.cancel()
    focusStateFlow.value = Triple(false, 0, null)
    focus90DismissedFlow.value = false
  }

  fun dismiss90MinCheck() {
    focus90DismissedFlow.value = true
  }

  // --- Pause 10m Timer ---
  fun togglePauseTimer() {
    val (running, rem) = pauseTimerFlow.value
    if (running) {
      pauseJob?.cancel()
      pauseTimerFlow.value = false to rem
    } else {
      val startRem = if (rem <= 0) 600 else rem
      pauseTimerFlow.value = true to startRem
      pauseJob?.cancel()
      pauseJob = viewModelScope.launch {
        while (true) {
          delay(1000)
          val cur = pauseTimerFlow.value
          if (!cur.first) break
          if (cur.second <= 1) {
            pauseTimerFlow.value = false to 0
            break
          }
          pauseTimerFlow.value = true to (cur.second - 1)
        }
      }
    }
  }

  fun resetPauseTimer() {
    pauseJob?.cancel()
    pauseTimerFlow.value = false to 600
  }

  // --- Exercise 10m Timer ---
  fun toggleExerciseTimer() {
    val (running, rem) = exerciseTimerFlow.value
    if (running) {
      exerciseJob?.cancel()
      exerciseTimerFlow.value = false to rem
    } else {
      val startRem = if (rem <= 0) 600 else rem
      exerciseTimerFlow.value = true to startRem
      exerciseJob?.cancel()
      exerciseJob = viewModelScope.launch {
        while (true) {
          delay(1000)
          val cur = exerciseTimerFlow.value
          if (!cur.first) break
          if (cur.second <= 1) {
            exerciseTimerFlow.value = false to 0
            break
          }
          exerciseTimerFlow.value = true to (cur.second - 1)
        }
      }
    }
  }

  fun resetExerciseTimer() {
    exerciseJob?.cancel()
    exerciseTimerFlow.value = false to 600
  }

  // --- Master List & Study ---
  fun addTopic(systemId: Long, name: String, tier: Tier, notes: String) {
    viewModelScope.launch {
      repo.addTopic(systemId, name, tier, notes)
      snackbarFlow.value = "Topic added."
    }
  }

  fun updateTopic(topic: TopicEntity) {
    viewModelScope.launch { repo.updateTopic(topic) }
  }

  fun splitTopic(topic: TopicEntity, names: List<String>) {
    viewModelScope.launch {
      repo.splitTopic(topic, names)
      snackbarFlow.value = "Topic split into ${names.size} entries."
    }
  }

  fun mergeTopics(primary: TopicEntity, secondary: TopicEntity) {
    viewModelScope.launch {
      repo.mergeTopics(primary, secondary)
      snackbarFlow.value = "Topics merged."
    }
  }

  fun importMasterList(content: String, isCsv: Boolean) {
    viewModelScope.launch {
      val count = runCatching { repo.importMasterList(content, isCsv) }.getOrElse { -1 }
      snackbarFlow.value = if (count >= 0) "Imported $count new topic(s)." else "Could not parse import file."
    }
  }

  suspend fun exportMasterListJson(): String = withContext(Dispatchers.IO) {
    repo.exportMasterListJson()
  }

  fun logStudySession(
    topicId: Long,
    tracks: Set<TrackType>,
    amount: StudyAmount,
    minutes: Int?,
    note: String,
  ) {
    viewModelScope.launch {
      val warning = repo.logStudySession(topicId, tracks, amount, minutes, note)
      resetFocusTimer()
      activeSheetFlow.value = ActiveSheet.None
      snackbarFlow.value = warning ?: "Study session saved."
    }
  }

  fun completeReview(review: ReviewEntity, rating: ReviewRating, updatedGapNote: String?) {
    viewModelScope.launch {
      val warning = repo.completeReview(review, rating, updatedGapNote)
      snackbarFlow.value = warning ?: "Review rated ${rating.label}."
    }
  }

  // --- Sleep ---
  fun saveSleepLog(
    dateEpochDay: Long,
    bedtimeMillis: Long,
    wakeTimeMillis: Long,
    sleepOnsetMin: Int?,
    quality: Int,
    interruptions: List<Triple<Long, Int, String?>>,
  ) {
    viewModelScope.launch {
      repo.saveSleepLog(dateEpochDay, bedtimeMillis, wakeTimeMillis, sleepOnsetMin, quality, interruptions)
      activeSheetFlow.value = ActiveSheet.None
      snackbarFlow.value = "Sleep log saved."
    }
  }

  fun addNap(dateEpochDay: Long, startMillis: Long, durationMinutes: Int) {
    viewModelScope.launch {
      repo.addNap(dateEpochDay, startMillis, durationMinutes)
      snackbarFlow.value = "Nap recorded (${durationMinutes}m)."
    }
  }

  fun deleteNap(id: Long) {
    viewModelScope.launch { repo.deleteNap(id) }
  }

  // --- Exercise ---
  fun logExercise(type: String, minutes: Int?, promptId: Long? = null) {
    viewModelScope.launch {
      repo.logExercise(type, minutes, promptId)
      resetExerciseTimer()
      activeSheetFlow.value = ActiveSheet.None
      snackbarFlow.value = "Movement logged."
    }
  }

  // --- Pause, Lapse, Avoidance, Mood ---
  fun logUrge(before: Int, after: Int?, redirectUsed: String?, passed: String, trigger: String?) {
    viewModelScope.launch {
      repo.logUrge(before, after, redirectUsed, passed, trigger)
      resetPauseTimer()
      activeSheetFlow.value = ActiveSheet.None
      snackbarFlow.value = "Check-in saved."
    }
  }

  fun logLapseReview(ledUpTo: String, trigger: String, changePlan: String, nextIfThen: String) {
    viewModelScope.launch {
      repo.logLapseReview(ledUpTo, trigger, changePlan, nextIfThen)
      activeSheetFlow.value = ActiveSheet.None
      snackbarFlow.value = "Review saved. Keep moving forward."
    }
  }

  fun logAvoidance(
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
    startFiveMinNow: Boolean,
  ) {
    viewModelScope.launch {
      repo.logAvoidance(
        topicId = topicId,
        thought = thought,
        feeling = feeling,
        body = body,
        behavior = behavior,
        balancedThought = balancedThought,
        firstStep = firstStep,
        cue = cue,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
      )
      if (!cue.isNullOrBlank() && reminderHour != null) {
        ReminderScheduler.rescheduleAll(getApplication())
      }
      activeSheetFlow.value = ActiveSheet.None
      if (startFiveMinNow) {
        startOrToggleFocusTimer(topicId)
        snackbarFlow.value = "5-minute step started: $firstStep"
      } else {
        snackbarFlow.value = "Avoidance check saved."
      }
    }
  }

  fun toggleIfThenPlan(plan: IfThenPlanEntity) {
    viewModelScope.launch {
      repo.toggleIfThenPlan(plan)
      ReminderScheduler.rescheduleAll(getApplication())
    }
  }

  fun logMood(mood: String, urgeLevel: Int?, note: String) {
    viewModelScope.launch {
      repo.logMood(mood, urgeLevel, note)
      snackbarFlow.value = "Quick log saved."
    }
  }

  // --- English & Weekly Review ---
  fun logEnglishTask(type: String, minutes: Int?, note: String) {
    viewModelScope.launch {
      repo.logEnglishTask(type, minutes, note)
      snackbarFlow.value = "English session logged."
    }
  }

  fun addVocabCard(term: String, example: String) {
    viewModelScope.launch {
      repo.addVocabCard(term, example)
      snackbarFlow.value = "Vocab card added."
    }
  }

  fun reviewVocabCard(card: VocabCardEntity, remembered: Boolean) {
    viewModelScope.launch { repo.reviewVocabCard(card, remembered) }
  }

  fun saveWeeklyReview(worked: String, obstacles: String, ruleChange: String, nextFocus: String) {
    viewModelScope.launch {
      val s = uiState.value
      val weekStart = s.today.minusDays(6).toEpochDay()
      val summaryJson = JSONObject().apply {
        put("avgSleep7dMin", s.sleepStats.avg7Day24hMinutes ?: 0)
        put("wakeSdMin", s.sleepStats.wakeConsistencySdMinutes7d ?: -1)
        put("exerciseSessions7d", s.weeklyExerciseCount)
        put("coveredA", s.studyProgress?.coveredATopics ?: 0)
        put("totalA", s.studyProgress?.totalATopics ?: 0)
        put("reviewsOnTimePct", s.studyProgress?.reviewsOnTimePercent ?: -1)
        put("avoidanceCount", s.behaviorInsights?.avoidanceCount ?: 0)
        put("urgesResisted", s.behaviorInsights?.urgesResistedCount ?: 0)
      }.toString()
      repo.saveWeeklyReview(weekStart, summaryJson, worked, obstacles, ruleChange, nextFocus)
      activeSheetFlow.value = ActiveSheet.None
      snackbarFlow.value = "Weekly review saved."
    }
  }

  // --- Settings & Backup ---
  fun updateSetting(key: String, value: String, rescheduleAlarms: Boolean = false) {
    viewModelScope.launch {
      repo.setSetting(key, value)
      if (rescheduleAlarms) {
        ReminderScheduler.rescheduleAll(getApplication())
      }
    }
  }

  fun updateExamSettings(examDateEpochDay: Long?, dailyCapMin: Int) {
    viewModelScope.launch {
      repo.updateExamSetting(examDateEpochDay, dailyCapMin)
      snackbarFlow.value = "Exam settings updated & schedule balanced."
    }
  }

  suspend fun exportBackupBytes(passphrase: String): ByteArray = withContext(Dispatchers.IO) {
    repo.exportEncryptedBackup(passphrase)
  }

  fun restoreBackupBytes(bytes: ByteArray, passphrase: String) {
    viewModelScope.launch {
      val ok = runCatching {
        withContext(Dispatchers.IO) { repo.restoreEncryptedBackup(bytes, passphrase) }
        ReminderScheduler.rescheduleAll(getApplication())
      }.isSuccess
      snackbarFlow.value = if (ok) "Encrypted backup restored." else "Wrong passphrase or invalid backup file."
    }
  }

  companion object {
    fun formatMin(totalMin: Int): String {
      val normalized = ((totalMin % 1440) + 1440) % 1440
      return "%02d:%02d".format(normalized / 60, normalized % 60)
    }

    fun isRunningOnEmulator(): Boolean {
      val fp = android.os.Build.FINGERPRINT.lowercase()
      val model = android.os.Build.MODEL.lowercase()
      val hw = android.os.Build.HARDWARE.lowercase()
      val product = android.os.Build.PRODUCT.lowercase()
      return fp.contains("generic") ||
        fp.contains("emulator") ||
        model.contains("emulator") ||
        model.contains("android sdk built for") ||
        hw.contains("ranchu") ||
        hw.contains("goldfish") ||
        product.contains("sdk_gphone") ||
        product.contains("emulator")
    }
  }

  private data class BaseStudyBundle(
    val systems: List<MedicalSystemEntity>,
    val topics: List<TopicEntity>,
    val tracks: List<TrackEntity>,
    val sessions: List<StudySessionEntity>,
    val reviews: List<ReviewEntity>,
  )

  private data class SleepExBundle(
    val examSetting: ExamSettingEntity,
    val sleepEntries: List<SleepEntryEntity>,
    val naps: List<NapEntity>,
    val interruptions: List<NightInterruptionEntity>,
    val exerciseSessions: List<ExerciseSessionEntity>,
    val exercisePrompts: List<ExercisePromptEntity>,
  )

  private data class BehaviorBundle(
    val urgeLogs: List<UrgeLogEntity>,
    val lapseReviews: List<LapseReviewEntity>,
    val avoidanceEntries: List<AvoidanceEntryEntity>,
    val ifThenPlans: List<IfThenPlanEntity>,
    val moodLogs: List<MoodLogEntity>,
  )

  private data class ExtraBundle(
    val englishTasks: List<EnglishTaskEntity>,
    val vocabCards: List<VocabCardEntity>,
    val weeklyReviews: List<WeeklyReviewEntity>,
    val settings: Map<String, String>,
  )

  private data class UiControlBundle(
    val activeSheet: ActiveSheet,
    val unlockedInSession: Boolean,
    val focusState: Triple<Boolean, Int, Long?>,
    val focus90Dismissed: Boolean,
    val pauseTimer: Pair<Boolean, Int>,
    val exerciseTimer: Pair<Boolean, Int>,
    val snackbar: String?,
  )
}
