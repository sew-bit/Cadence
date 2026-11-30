package com.example.domain

import com.example.data.db.MedicalSystemEntity
import com.example.data.db.ReviewEntity
import com.example.data.db.ReviewRating
import com.example.data.db.StudySessionEntity
import com.example.data.db.Tier
import com.example.data.db.TopicEntity
import com.example.data.db.TopicStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.roundToInt

object StudyAnalytics {

  data class SystemCoverage(
    val system: MedicalSystemEntity,
    val totalA: Int,
    val coveredA: Int,
    val totalB: Int,
    val coveredB: Int,
    val totalC: Int,
    val coveredC: Int,
  ) {
    val totalAll: Int get() = totalA + totalB + totalC
    val coveredAll: Int get() = coveredA + coveredB + coveredC
    val overallPercent: Int get() = if (totalAll == 0) 0 else ((coveredAll * 100f) / totalAll).roundToInt()
    val aPercent: Int get() = if (totalA == 0) 0 else ((coveredA * 100f) / totalA).roundToInt()
  }

  data class StudyProgressSummary(
    val totalATopics: Int,
    val coveredATopics: Int,
    val totalBTopics: Int,
    val coveredBTopics: Int,
    val totalCTopics: Int,
    val coveredCTopics: Int,
    val revised2xPlusCount: Int,
    val revised3xPlusCount: Int,
    val revised4xCount: Int,
    val rolling14DayTopicsPerDay: Double,
    val estimatedACompletionDate: LocalDate?,
    val reviewsOnTimePercent: Int?,
    val easyRatingPercent: Int?,
    val systemCoverages: List<SystemCoverage>,
  )

  fun nextBestTopic(
    topics: List<TopicEntity>,
    systems: List<MedicalSystemEntity>,
    recentSystemId: Long?,
  ): TopicEntity? {
    val systemOrder = systems.associate { it.id to it.sortOrder }
    return topics
      .filter { !it.parked && it.status == TopicStatus.NOT_STARTED.name }
      .sortedWith(
        compareBy<TopicEntity>(
          { tierRank(Tier.fromString(it.tier)) },
          { if (recentSystemId != null && it.systemId == recentSystemId) 0 else 1 },
          { systemOrder[it.systemId] ?: 999 },
          { it.name },
        )
      )
      .firstOrNull()
  }

  fun untouchedATierCount(topics: List<TopicEntity>): Int =
    topics.count { !it.parked && it.tier == Tier.A.name && it.status == TopicStatus.NOT_STARTED.name }

  fun computeProgress(
    systems: List<MedicalSystemEntity>,
    topics: List<TopicEntity>,
    sessions: List<StudySessionEntity>,
    reviews: List<ReviewEntity>,
    today: LocalDate,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): StudyProgressSummary {
    val activeTopics = topics.filter { !it.parked }
    fun isCovered(t: TopicEntity) = t.status != TopicStatus.NOT_STARTED.name

    val totalA = activeTopics.count { it.tier == Tier.A.name }
    val coveredA = activeTopics.count { it.tier == Tier.A.name && isCovered(it) }
    val totalB = activeTopics.count { it.tier == Tier.B.name }
    val coveredB = activeTopics.count { it.tier == Tier.B.name && isCovered(it) }
    val totalC = activeTopics.count { it.tier == Tier.C.name }
    val coveredC = activeTopics.count { it.tier == Tier.C.name && isCovered(it) }

    val revised2x = activeTopics.count {
      it.status in setOf(TopicStatus.REVISED_2X.name, TopicStatus.REVISED_3X.name, TopicStatus.REVISED_4X.name)
    }
    val revised3x = activeTopics.count {
      it.status in setOf(TopicStatus.REVISED_3X.name, TopicStatus.REVISED_4X.name)
    }
    val revised4x = activeTopics.count { it.status == TopicStatus.REVISED_4X.name }

    // Rolling 14-day average of distinct topics newly started
    val fourteenDaysAgo = today.minusDays(13)
    val firstSessionDayByTopic = sessions
      .groupBy { it.topicId }
      .mapValues { (_, list) ->
        val minTs = list.minOf { it.createdAtMillis }
        Instant.ofEpochMilli(minTs).atZone(zoneId).toLocalDate()
      }
    val startedLast14Days = firstSessionDayByTopic.values.count { !it.isBefore(fourteenDaysAgo) && !it.isAfter(today) }
    val ratePerDay = startedLast14Days / 14.0
    val remainingA = (totalA - coveredA).coerceAtLeast(0)
    val estDate = when {
      remainingA == 0 && totalA > 0 -> today
      ratePerDay > 0.01 -> today.plusDays(ceil(remainingA / ratePerDay).toLong())
      else -> null
    }

    val doneReviews = reviews.filter { it.doneAtMillis != null }
    val onTimePct = if (doneReviews.isEmpty()) null else {
      val onTime = doneReviews.count { rev ->
        val doneDay = Instant.ofEpochMilli(rev.doneAtMillis!!).atZone(zoneId).toLocalDate().toEpochDay()
        doneDay <= rev.dueDateEpochDay
      }
      ((onTime * 100f) / doneReviews.size).roundToInt()
    }

    val ratedReviews = doneReviews.filter { it.rating != null }
    val easyPct = if (ratedReviews.isEmpty()) null else {
      val easy = ratedReviews.count { it.rating == ReviewRating.EASY.name }
      ((easy * 100f) / ratedReviews.size).roundToInt()
    }

    val coverages = systems.sortedBy { it.sortOrder }.map { sys ->
      val sysTopics = activeTopics.filter { it.systemId == sys.id }
      SystemCoverage(
        system = sys,
        totalA = sysTopics.count { it.tier == Tier.A.name },
        coveredA = sysTopics.count { it.tier == Tier.A.name && isCovered(it) },
        totalB = sysTopics.count { it.tier == Tier.B.name },
        coveredB = sysTopics.count { it.tier == Tier.B.name && isCovered(it) },
        totalC = sysTopics.count { it.tier == Tier.C.name },
        coveredC = sysTopics.count { it.tier == Tier.C.name && isCovered(it) },
      )
    }

    return StudyProgressSummary(
      totalATopics = totalA,
      coveredATopics = coveredA,
      totalBTopics = totalB,
      coveredBTopics = coveredB,
      totalCTopics = totalC,
      coveredCTopics = coveredC,
      revised2xPlusCount = revised2x,
      revised3xPlusCount = revised3x,
      revised4xCount = revised4x,
      rolling14DayTopicsPerDay = ratePerDay,
      estimatedACompletionDate = estDate,
      reviewsOnTimePercent = onTimePct,
      easyRatingPercent = easyPct,
      systemCoverages = coverages,
    )
  }

  private fun tierRank(tier: Tier): Int = when (tier) {
    Tier.A -> 0
    Tier.B -> 1
    Tier.C -> 2
  }
}
