package com.example.data.export

import com.example.data.db.*
import com.example.security.KeystoreCryptoManager
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {

  suspend fun createEncryptedBackup(dao: CadenceDao, passphrase: String): ByteArray {
    val root = JSONObject()
    root.put("version", 1)
    root.put("exportedAtMillis", System.currentTimeMillis())

    root.put("systems", JSONArray().apply {
      dao.getSystemsOnce().forEach { s ->
        put(JSONObject().apply {
          put("id", s.id)
          put("name", s.name)
          put("sortOrder", s.sortOrder)
        })
      }
    })

    root.put("topics", JSONArray().apply {
      dao.getTopicsOnce().forEach { t ->
        put(JSONObject().apply {
          put("id", t.id)
          put("systemId", t.systemId)
          put("name", t.name)
          put("tier", t.tier)
          put("status", t.status)
          put("parked", t.parked)
          put("notes", t.notes)
          put("updatedAtMillis", t.updatedAtMillis)
        })
      }
    })

    root.put("tracks", JSONArray().apply {
      val topics = dao.getTopicsOnce()
      topics.forEach { topic ->
        dao.getTracksForTopic(topic.id).forEach { tr ->
          put(JSONObject().apply {
            put("id", tr.id)
            put("topicId", tr.topicId)
            put("type", tr.type)
          })
        }
      }
    })

    root.put("study_sessions", JSONArray().apply {
      dao.getStudySessionsOnce().forEach { ss ->
        put(JSONObject().apply {
          put("id", ss.id)
          put("topicId", ss.topicId)
          put("trackIdsCsv", ss.trackIdsCsv)
          put("amount", ss.amount)
          put("minutes", ss.minutes ?: JSONObject.NULL)
          put("note", ss.note)
          put("createdAtMillis", ss.createdAtMillis)
          put("tzOffsetSec", ss.tzOffsetSec)
        })
      }
    })

    root.put("reviews", JSONArray().apply {
      dao.getReviewsOnce().forEach { r ->
        put(JSONObject().apply {
          put("id", r.id)
          put("topicId", r.topicId)
          put("trackId", r.trackId ?: JSONObject.NULL)
          put("dueDateEpochDay", r.dueDateEpochDay)
          put("doneAtMillis", r.doneAtMillis ?: JSONObject.NULL)
          put("rating", r.rating ?: JSONObject.NULL)
          put("reviewNo", r.reviewNo)
          put("intervalDays", r.intervalDays)
          put("estimatedMinutes", r.estimatedMinutes)
          put("tzOffsetSec", r.tzOffsetSec)
        })
      }
    })

    dao.getExamSettingOnce()?.let { ex ->
      root.put("exam_setting", JSONObject().apply {
        put("examDateEpochDay", ex.examDateEpochDay ?: JSONObject.NULL)
        put("dailyReviewCapMin", ex.dailyReviewCapMin)
      })
    }

    root.put("sleep_entries", JSONArray().apply {
      dao.getSleepEntriesOnce().forEach { se ->
        put(JSONObject().apply {
          put("id", se.id)
          put("dateEpochDay", se.dateEpochDay)
          put("bedtimeEpochMillis", se.bedtimeEpochMillis)
          put("sleepOnsetMin", se.sleepOnsetMin ?: JSONObject.NULL)
          put("wakeTimeEpochMillis", se.wakeTimeEpochMillis)
          put("quality", se.quality)
          put("createdAtMillis", se.createdAtMillis)
          put("tzOffsetSec", se.tzOffsetSec)
        })
      }
    })

    root.put("naps", JSONArray().apply {
      dao.getNapsOnce().forEach { n ->
        put(JSONObject().apply {
          put("id", n.id)
          put("dateEpochDay", n.dateEpochDay)
          put("startEpochMillis", n.startEpochMillis)
          put("endEpochMillis", n.endEpochMillis ?: JSONObject.NULL)
          put("durationMinutes", n.durationMinutes)
        })
      }
    })

    root.put("night_interruptions", JSONArray().apply {
      dao.getNightInterruptionsOnce().forEach { ni ->
        put(JSONObject().apply {
          put("id", ni.id)
          put("sleepEntryId", ni.sleepEntryId)
          put("approxTimeEpochMillis", ni.approxTimeEpochMillis)
          put("minutes", ni.minutes)
          put("reason", ni.reason ?: JSONObject.NULL)
        })
      }
    })

    root.put("exercise_sessions", JSONArray().apply {
      dao.getExerciseSessionsOnce().forEach { ex ->
        put(JSONObject().apply {
          put("id", ex.id)
          put("dateEpochDay", ex.dateEpochDay)
          put("type", ex.type)
          put("minutes", ex.minutes ?: JSONObject.NULL)
          put("createdAtMillis", ex.createdAtMillis)
          put("tzOffsetSec", ex.tzOffsetSec)
        })
      }
    })

    root.put("urge_logs", JSONArray().apply {
      dao.getUrgeLogsOnce().forEach { u ->
        put(JSONObject().apply {
          put("id", u.id)
          put("tsMillis", u.tsMillis)
          put("tzOffsetSec", u.tzOffsetSec)
          put("urgeBefore", u.urgeBefore)
          put("urgeAfter", u.urgeAfter ?: JSONObject.NULL)
          put("redirectUsed", u.redirectUsed ?: JSONObject.NULL)
          put("passed", u.passed)
          put("trigger", u.trigger ?: JSONObject.NULL)
        })
      }
    })

    root.put("lapse_reviews", JSONArray().apply {
      dao.getLapseReviewsOnce().forEach { l ->
        put(JSONObject().apply {
          put("id", l.id)
          put("tsMillis", l.tsMillis)
          put("tzOffsetSec", l.tzOffsetSec)
          put("ledUpTo", l.ledUpTo)
          put("trigger", l.trigger)
          put("changePlan", l.changePlan)
          put("nextIfThen", l.nextIfThen)
        })
      }
    })

    root.put("avoidance_entries", JSONArray().apply {
      dao.getAvoidanceEntriesOnce().forEach { a ->
        put(JSONObject().apply {
          put("id", a.id)
          put("tsMillis", a.tsMillis)
          put("tzOffsetSec", a.tzOffsetSec)
          put("topicId", a.topicId ?: JSONObject.NULL)
          put("thought", a.thought)
          put("feeling", a.feeling)
          put("body", a.body)
          put("behavior", a.behavior)
          put("balancedThought", a.balancedThought)
          put("firstStep", a.firstStep)
          put("ifThen", a.ifThen ?: JSONObject.NULL)
        })
      }
    })

    root.put("if_then_plans", JSONArray().apply {
      dao.getAllIfThenPlansOnce().forEach { p ->
        put(JSONObject().apply {
          put("id", p.id)
          put("cue", p.cue)
          put("action", p.action)
          put("reminderHour", p.reminderHour ?: JSONObject.NULL)
          put("reminderMinute", p.reminderMinute ?: JSONObject.NULL)
          put("active", p.active)
        })
      }
    })

    root.put("mood_logs", JSONArray().apply {
      dao.getMoodLogsOnce().forEach { m ->
        put(JSONObject().apply {
          put("id", m.id)
          put("tsMillis", m.tsMillis)
          put("tzOffsetSec", m.tzOffsetSec)
          put("mood", m.mood)
          put("urgeLevel", m.urgeLevel ?: JSONObject.NULL)
          put("note", m.note)
        })
      }
    })

    root.put("english_tasks", JSONArray().apply {
      dao.getEnglishTasksOnce().forEach { e ->
        put(JSONObject().apply {
          put("id", e.id)
          put("dateEpochDay", e.dateEpochDay)
          put("type", e.type)
          put("minutes", e.minutes ?: JSONObject.NULL)
          put("note", e.note)
          put("createdAtMillis", e.createdAtMillis)
        })
      }
    })

    root.put("vocab_cards", JSONArray().apply {
      dao.getVocabCardsOnce().forEach { v ->
        put(JSONObject().apply {
          put("id", v.id)
          put("term", v.term)
          put("exampleSentence", v.exampleSentence)
          put("nextDueEpochDay", v.nextDueEpochDay)
          put("intervalDays", v.intervalDays)
          put("reviewCount", v.reviewCount)
        })
      }
    })

    root.put("weekly_reviews", JSONArray().apply {
      dao.getWeeklyReviewsOnce().forEach { w ->
        put(JSONObject().apply {
          put("id", w.id)
          put("weekStartEpochDay", w.weekStartEpochDay)
          put("summaryJson", w.summaryJson)
          put("worked", w.worked)
          put("obstacles", w.obstacles)
          put("ruleChange", w.ruleChange)
          put("nextFocus", w.nextFocus)
          put("createdAtMillis", w.createdAtMillis)
        })
      }
    })

    root.put("settings", JSONArray().apply {
      dao.getSettingsOnce().forEach { st ->
        // Keep PIN local unless restored intentionally, still store non-sensitive settings cleanly
        if (st.key != SettingsKeys.PIN_HASH && st.key != SettingsKeys.PIN_SALT) {
          put(JSONObject().apply {
            put("key", st.key)
            put("value", st.value)
          })
        }
      }
    })

    val plainBytes = root.toString().toByteArray(Charsets.UTF_8)
    return KeystoreCryptoManager.encryptBackup(plainBytes, passphrase)
  }

  suspend fun restoreEncryptedBackup(dao: CadenceDao, encryptedBytes: ByteArray, passphrase: String) {
    val plain = KeystoreCryptoManager.decryptBackup(encryptedBytes, passphrase)
    val root = JSONObject(String(plain, Charsets.UTF_8))

    // Clear child tables first, then parent tables
    dao.clearNightInterruptions()
    dao.clearNaps()
    dao.clearSleepEntries()
    dao.clearReviews()
    dao.clearStudySessions()
    dao.clearTracks()
    dao.clearTopics()
    dao.clearSystems()
    dao.clearExamSetting()
    dao.clearExerciseSessions()
    dao.clearUrgeLogs()
    dao.clearLapseReviews()
    dao.clearAvoidanceEntries()
    dao.clearIfThenPlans()
    dao.clearMoodLogs()
    dao.clearEnglishTasks()
    dao.clearVocabCards()
    dao.clearWeeklyReviews()

    root.optJSONArray("systems")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertSystem(MedicalSystemEntity(o.getLong("id"), o.getString("name"), o.getInt("sortOrder")))
      }
    }
    root.optJSONArray("topics")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertTopic(
          TopicEntity(
            id = o.getLong("id"),
            systemId = o.getLong("systemId"),
            name = o.getString("name"),
            tier = o.getString("tier"),
            status = o.getString("status"),
            parked = o.optBoolean("parked", false),
            notes = o.optString("notes", ""),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
          )
        )
      }
    }
    root.optJSONArray("tracks")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertTrack(TrackEntity(o.getLong("id"), o.getLong("topicId"), o.getString("type")))
      }
    }
    root.optJSONArray("study_sessions")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertStudySession(
          StudySessionEntity(
            id = o.getLong("id"),
            topicId = o.getLong("topicId"),
            trackIdsCsv = o.getString("trackIdsCsv"),
            amount = o.getString("amount"),
            minutes = if (o.isNull("minutes")) null else o.getInt("minutes"),
            note = o.optString("note", ""),
            createdAtMillis = o.getLong("createdAtMillis"),
            tzOffsetSec = o.getInt("tzOffsetSec"),
          )
        )
      }
    }
    root.optJSONArray("reviews")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertReview(
          ReviewEntity(
            id = o.getLong("id"),
            topicId = o.getLong("topicId"),
            trackId = if (o.isNull("trackId")) null else o.getLong("trackId"),
            dueDateEpochDay = o.getLong("dueDateEpochDay"),
            doneAtMillis = if (o.isNull("doneAtMillis")) null else o.getLong("doneAtMillis"),
            rating = if (o.isNull("rating")) null else o.getString("rating"),
            reviewNo = o.getInt("reviewNo"),
            intervalDays = o.getInt("intervalDays"),
            estimatedMinutes = o.optInt("estimatedMinutes", 10),
            tzOffsetSec = o.optInt("tzOffsetSec", 10800),
          )
        )
      }
    }
    root.optJSONObject("exam_setting")?.let { o ->
      dao.saveExamSetting(
        ExamSettingEntity(
          id = 1,
          examDateEpochDay = if (o.isNull("examDateEpochDay")) null else o.getLong("examDateEpochDay"),
          dailyReviewCapMin = o.optInt("dailyReviewCapMin", 45),
        )
      )
    }
    root.optJSONArray("sleep_entries")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertSleepEntry(
          SleepEntryEntity(
            id = o.getLong("id"),
            dateEpochDay = o.getLong("dateEpochDay"),
            bedtimeEpochMillis = o.getLong("bedtimeEpochMillis"),
            sleepOnsetMin = if (o.isNull("sleepOnsetMin")) null else o.getInt("sleepOnsetMin"),
            wakeTimeEpochMillis = o.getLong("wakeTimeEpochMillis"),
            quality = o.getInt("quality"),
            createdAtMillis = o.getLong("createdAtMillis"),
            tzOffsetSec = o.getInt("tzOffsetSec"),
          )
        )
      }
    }
    root.optJSONArray("naps")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertNap(
          NapEntity(
            id = o.getLong("id"),
            dateEpochDay = o.getLong("dateEpochDay"),
            startEpochMillis = o.getLong("startEpochMillis"),
            endEpochMillis = if (o.isNull("endEpochMillis")) null else o.getLong("endEpochMillis"),
            durationMinutes = o.getInt("durationMinutes"),
          )
        )
      }
    }
    root.optJSONArray("night_interruptions")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertNightInterruption(
          NightInterruptionEntity(
            id = o.getLong("id"),
            sleepEntryId = o.getLong("sleepEntryId"),
            approxTimeEpochMillis = o.getLong("approxTimeEpochMillis"),
            minutes = o.getInt("minutes"),
            reason = if (o.isNull("reason")) null else o.getString("reason"),
          )
        )
      }
    }
    root.optJSONArray("exercise_sessions")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertExerciseSession(
          ExerciseSessionEntity(
            id = o.getLong("id"),
            dateEpochDay = o.getLong("dateEpochDay"),
            type = o.getString("type"),
            minutes = if (o.isNull("minutes")) null else o.getInt("minutes"),
            createdAtMillis = o.getLong("createdAtMillis"),
            tzOffsetSec = o.getInt("tzOffsetSec"),
          )
        )
      }
    }
    root.optJSONArray("urge_logs")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertUrgeLog(
          UrgeLogEntity(
            id = o.getLong("id"),
            tsMillis = o.getLong("tsMillis"),
            tzOffsetSec = o.getInt("tzOffsetSec"),
            urgeBefore = o.getInt("urgeBefore"),
            urgeAfter = if (o.isNull("urgeAfter")) null else o.getInt("urgeAfter"),
            redirectUsed = if (o.isNull("redirectUsed")) null else o.getString("redirectUsed"),
            passed = o.getString("passed"),
            trigger = if (o.isNull("trigger")) null else o.getString("trigger"),
          )
        )
      }
    }
    root.optJSONArray("lapse_reviews")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertLapseReview(
          LapseReviewEntity(
            id = o.getLong("id"),
            tsMillis = o.getLong("tsMillis"),
            tzOffsetSec = o.getInt("tzOffsetSec"),
            ledUpTo = o.getString("ledUpTo"),
            trigger = o.getString("trigger"),
            changePlan = o.getString("changePlan"),
            nextIfThen = o.getString("nextIfThen"),
          )
        )
      }
    }
    root.optJSONArray("avoidance_entries")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertAvoidanceEntry(
          AvoidanceEntryEntity(
            id = o.getLong("id"),
            tsMillis = o.getLong("tsMillis"),
            tzOffsetSec = o.getInt("tzOffsetSec"),
            topicId = if (o.isNull("topicId")) null else o.getLong("topicId"),
            thought = o.getString("thought"),
            feeling = o.getString("feeling"),
            body = o.getString("body"),
            behavior = o.getString("behavior"),
            balancedThought = o.getString("balancedThought"),
            firstStep = o.getString("firstStep"),
            ifThen = if (o.isNull("ifThen")) null else o.getString("ifThen"),
          )
        )
      }
    }
    root.optJSONArray("if_then_plans")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertIfThenPlan(
          IfThenPlanEntity(
            id = o.getLong("id"),
            cue = o.getString("cue"),
            action = o.getString("action"),
            reminderHour = if (o.isNull("reminderHour")) null else o.getInt("reminderHour"),
            reminderMinute = if (o.isNull("reminderMinute")) null else o.getInt("reminderMinute"),
            active = o.optBoolean("active", true),
          )
        )
      }
    }
    root.optJSONArray("mood_logs")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertMoodLog(
          MoodLogEntity(
            id = o.getLong("id"),
            tsMillis = o.getLong("tsMillis"),
            tzOffsetSec = o.getInt("tzOffsetSec"),
            mood = o.getString("mood"),
            urgeLevel = if (o.isNull("urgeLevel")) null else o.getInt("urgeLevel"),
            note = o.optString("note", ""),
          )
        )
      }
    }
    root.optJSONArray("english_tasks")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertEnglishTask(
          EnglishTaskEntity(
            id = o.getLong("id"),
            dateEpochDay = o.getLong("dateEpochDay"),
            type = o.getString("type"),
            minutes = if (o.isNull("minutes")) null else o.getInt("minutes"),
            note = o.optString("note", ""),
            createdAtMillis = o.getLong("createdAtMillis"),
          )
        )
      }
    }
    root.optJSONArray("vocab_cards")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertVocabCard(
          VocabCardEntity(
            id = o.getLong("id"),
            term = o.getString("term"),
            exampleSentence = o.getString("exampleSentence"),
            nextDueEpochDay = o.getLong("nextDueEpochDay"),
            intervalDays = o.optInt("intervalDays", 1),
            reviewCount = o.optInt("reviewCount", 0),
          )
        )
      }
    }
    root.optJSONArray("weekly_reviews")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.insertWeeklyReview(
          WeeklyReviewEntity(
            id = o.getLong("id"),
            weekStartEpochDay = o.getLong("weekStartEpochDay"),
            summaryJson = o.getString("summaryJson"),
            worked = o.getString("worked"),
            obstacles = o.getString("obstacles"),
            ruleChange = o.getString("ruleChange"),
            nextFocus = o.getString("nextFocus"),
            createdAtMillis = o.getLong("createdAtMillis"),
          )
        )
      }
    }
    root.optJSONArray("settings")?.let { arr ->
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        dao.putSetting(AppSettingEntity(o.getString("key"), o.getString("value")))
      }
    }
  }
}
