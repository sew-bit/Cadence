package com.example.data.db

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object SeedLoader {
  fun defaultExercisePrompts(): List<ExercisePromptEntity> = listOf(
    ExercisePromptEntity(
      text = "Pushups — build chest & posture momentum",
      type = "Pushups",
      repsBase = 5,
      repsCurrent = 5,
    ),
    ExercisePromptEntity(
      text = "Bodyweight squats — wake up large muscles",
      type = "Squats",
      repsBase = 8,
      repsCurrent = 8,
    ),
    ExercisePromptEntity(
      text = "Sit-ups or dead bugs — quick core brace",
      type = "Sit-ups",
      repsBase = 8,
      repsCurrent = 8,
    ),
    ExercisePromptEntity(
      text = "30-second plank — reset spinal alignment",
      type = "Plank",
      repsBase = 30,
      repsCurrent = 30,
    ),
    ExercisePromptEntity(
      text = "Wall sit — steady isometric focus",
      type = "Wall sit",
      repsBase = 30,
      repsCurrent = 30,
    ),
    ExercisePromptEntity(
      text = "Solo Muay Thai shadow-boxing round — 2 min crisp combos",
      type = "Shadow-boxing",
      repsBase = 2,
      repsCurrent = 2,
    ),
    ExercisePromptEntity(
      text = "5-minute brisk walk — daylight & circulation",
      type = "Walk",
      repsBase = 5,
      repsCurrent = 5,
    ),
  )

  fun defaultSettings(): List<AppSettingEntity> = listOf(
    AppSettingEntity(SettingsKeys.WAKE_TIME_MIN, (6 * 60 + 30).toString()), // 06:30
    AppSettingEntity(SettingsKeys.WEEKEND_WAKE_OFFSET_MIN, "0"),
    AppSettingEntity(SettingsKeys.BEDTIME_TARGET_MIN, (22 * 60 + 30).toString()), // 22:30
    AppSettingEntity(SettingsKeys.WIND_DOWN_OFFSET_MIN, "30"),
    AppSettingEntity(SettingsKeys.QUIET_START_MIN, (22 * 60 + 30).toString()), // 22:30
    AppSettingEntity(SettingsKeys.NOTIF_DAILY_CAP, "5"),
    AppSettingEntity(SettingsKeys.REV_EVE_TIME_MIN, (21 * 60).toString()), // 21:00
    AppSettingEntity(SettingsKeys.REV_MORNING_TIME_MIN, (8 * 60).toString()), // 08:00
    AppSettingEntity(SettingsKeys.REV_FOLLOWUP_TIME_MIN, (15 * 60).toString()), // 15:00
    AppSettingEntity(SettingsKeys.WEEKLY_REVIEW_DAY_OF_WEEK, "7"), // Sunday
    AppSettingEntity(SettingsKeys.WEEKLY_REVIEW_TIME_MIN, (19 * 60).toString()), // 19:00
    AppSettingEntity(SettingsKeys.CURRENT_PHASE, "2"), // MVP + Phase 1-2 active by default
    AppSettingEntity(SettingsKeys.THEME_MODE, "SYSTEM"),
    AppSettingEntity(SettingsKeys.BIOMETRIC_ENABLED, "false"),
  )

  suspend fun seedIfEmpty(context: Context, dao: CadenceDao) {
    if (dao.countSystems() == 0) {
      val jsonText = context.assets.open("internal_medicine_seed.json").bufferedReader().use { it.readText() }
      importSystemsJson(jsonText, dao)
    }
    if (dao.getExercisePromptsOnce().isEmpty()) {
      dao.insertExercisePrompts(defaultExercisePrompts())
    }
    if (dao.getExamSettingOnce() == null) {
      dao.saveExamSetting(ExamSettingEntity(id = 1, examDateEpochDay = null, dailyReviewCapMin = 45))
    }
    val existingSettings = dao.getSettingsOnce().associate { it.key to it.value }
    for (setting in defaultSettings()) {
      if (!existingSettings.containsKey(setting.key)) {
        dao.putSetting(setting)
      }
    }
  }

  suspend fun importSystemsJson(jsonText: String, dao: CadenceDao): Int {
    val root = JSONObject(jsonText)
    val systemsArr = root.optJSONArray("systems") ?: JSONArray()
    val existingSystems = dao.getSystemsOnce().associateBy { it.name.lowercase() }
    val existingTopics = dao.getTopicsOnce()
    var addedTopics = 0

    for (i in 0 until systemsArr.length()) {
      val sysObj = systemsArr.getJSONObject(i)
      val sysName = sysObj.getString("name").trim()
      val order = sysObj.optInt("order", i + 1)
      val systemId = existingSystems[sysName.lowercase()]?.id
        ?: dao.insertSystem(MedicalSystemEntity(name = sysName, sortOrder = order))

      val topicsArr = sysObj.optJSONArray("topics") ?: JSONArray()
      for (j in 0 until topicsArr.length()) {
        val topObj = topicsArr.getJSONObject(j)
        val topName = topObj.getString("name").trim()
        val tier = Tier.fromString(topObj.optString("tier", "B")).name
        val notes = topObj.optString("notes", "")
        val alreadyExists = existingTopics.any {
          it.systemId == systemId && it.name.equals(topName, ignoreCase = true)
        }
        if (!alreadyExists) {
          val topicId = dao.insertTopic(
            TopicEntity(
              systemId = systemId,
              name = topName,
              tier = tier,
              status = TopicStatus.NOT_STARTED.name,
              parked = topObj.optBoolean("parked", false),
              notes = notes,
            )
          )
          val tracksArr = topObj.optJSONArray("tracks")
          val trackTypes = if (tracksArr != null && tracksArr.length() > 0) {
            (0 until tracksArr.length()).map { idx -> TrackType.fromString(tracksArr.getString(idx)).name }
          } else {
            listOf(TrackType.CORE.name, TrackType.APPROACH.name, TrackType.PRACTICAL.name)
          }
          trackTypes.distinct().forEach { t ->
            dao.insertTrack(TrackEntity(topicId = topicId, type = t))
          }
          addedTopics++
        }
      }
    }
    return addedTopics
  }

  suspend fun importMasterCsv(csvText: String, dao: CadenceDao): Int {
    val lines = csvText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return 0
    val existingSystems = dao.getSystemsOnce().associateBy { it.name.lowercase() }.toMutableMap()
    val existingTopics = dao.getTopicsOnce().toMutableList()
    var nextOrder = (existingSystems.values.maxOfOrNull { it.sortOrder } ?: 0) + 1
    var imported = 0

    for ((idx, line) in lines.withIndex()) {
      val parts = line.split(",").map { it.trim().trim('"') }
      if (idx == 0 && parts.firstOrNull()?.equals("system", ignoreCase = true) == true) continue
      if (parts.size < 2) continue
      val sysName = parts[0].ifBlank { "General" }
      val topicName = parts[1].ifBlank { continue }
      val tier = Tier.fromString(parts.getOrElse(2) { "B" }).name
      val notes = parts.getOrElse(3) { "" }

      val systemId = existingSystems[sysName.lowercase()]?.id ?: run {
        val id = dao.insertSystem(MedicalSystemEntity(name = sysName, sortOrder = nextOrder++))
        existingSystems[sysName.lowercase()] = MedicalSystemEntity(id = id, name = sysName, sortOrder = nextOrder - 1)
        id
      }
      if (existingTopics.none { it.systemId == systemId && it.name.equals(topicName, ignoreCase = true) }) {
        val topicId = dao.insertTopic(
          TopicEntity(
            systemId = systemId,
            name = topicName,
            tier = tier,
            status = TopicStatus.NOT_STARTED.name,
            notes = notes,
          )
        )
        listOf(TrackType.CORE.name, TrackType.APPROACH.name, TrackType.PRACTICAL.name).forEach {
          dao.insertTrack(TrackEntity(topicId = topicId, type = it))
        }
        existingTopics.add(TopicEntity(id = topicId, systemId = systemId, name = topicName, tier = tier))
        imported++
      }
    }
    return imported
  }

  fun exportMasterListJson(
    systems: List<MedicalSystemEntity>,
    topics: List<TopicEntity>,
    tracks: List<TrackEntity>,
  ): String {
    val root = JSONObject()
    val sysArr = JSONArray()
    val tracksByTopic = tracks.groupBy { it.topicId }
    for (sys in systems.sortedBy { it.sortOrder }) {
      val sysObj = JSONObject()
      sysObj.put("name", sys.name)
      sysObj.put("order", sys.sortOrder)
      val topArr = JSONArray()
      for (topic in topics.filter { it.systemId == sys.id }) {
        val topObj = JSONObject()
        topObj.put("name", topic.name)
        topObj.put("tier", topic.tier)
        topObj.put("status", topic.status)
        topObj.put("parked", topic.parked)
        topObj.put("notes", topic.notes)
        val trArr = JSONArray()
        tracksByTopic[topic.id].orEmpty().forEach { trArr.put(it.type) }
        topObj.put("tracks", trArr)
        topArr.put(topObj)
      }
      sysObj.put("topics", topArr)
      sysArr.put(sysObj)
    }
    root.put("systems", sysArr)
    return root.toString(2)
  }
}

object SettingsKeys {
  const val WAKE_TIME_MIN = "wake_time_min"
  const val WEEKEND_WAKE_OFFSET_MIN = "weekend_wake_offset_min"
  const val BEDTIME_TARGET_MIN = "bedtime_target_min"
  const val WIND_DOWN_OFFSET_MIN = "wind_down_offset_min"
  const val QUIET_START_MIN = "quiet_start_min"
  const val NOTIF_DAILY_CAP = "notif_daily_cap"
  const val REV_EVE_TIME_MIN = "rev_eve_time_min"
  const val REV_MORNING_TIME_MIN = "rev_morning_time_min"
  const val REV_FOLLOWUP_TIME_MIN = "rev_followup_time_min"
  const val WEEKLY_REVIEW_DAY_OF_WEEK = "weekly_review_dow"
  const val WEEKLY_REVIEW_TIME_MIN = "weekly_review_time_min"
  const val CURRENT_PHASE = "current_phase"
  const val THEME_MODE = "theme_mode"
  const val PIN_HASH = "pin_hash"
  const val PIN_SALT = "pin_salt"
  const val BIOMETRIC_ENABLED = "biometric_enabled"
  const val LAST_FOCUSED_SYSTEM_ID = "last_focused_system_id"
  const val NOTIF_SENT_DAY = "notif_sent_day"
  const val NOTIF_SENT_COUNT = "notif_sent_count"
  const val SCREEN_PRIVACY_SECURE = "screen_privacy_secure"
}
