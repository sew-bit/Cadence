package com.example.domain

import com.example.data.db.ReviewEntity
import com.example.data.db.ReviewRating
import com.example.data.db.StudyAmount
import com.example.data.db.Tier
import com.example.data.db.TopicEntity
import kotlin.math.max
import kotlin.math.roundToInt

object RevisionScheduler {
  val BASE_INTERVALS = listOf(1, 4, 9, 25)

  data class ScheduledPlanResult(
    val reviewsToUpsert: List<ReviewEntity>,
    val warning: String? = null,
  )

  fun estimatedMinutes(amount: StudyAmount): Int = amount.estReviewMinutes

  /**
   * Computes initial 4-review schedule after first-pass study session.
   * Respects exam-date compression (final review >= 7 days before exam)
   * and daily load balancing (+/- 1 day).
   */
  fun scheduleAfterFirstPass(
    topic: TopicEntity,
    firstPassDay: Long,
    amount: StudyAmount,
    examDateEpochDay: Long?,
    dailyCapMin: Int,
    existingPendingReviews: List<ReviewEntity>,
    topicTierById: Map<Long, Tier>,
    tzOffsetSec: Int,
  ): ScheduledPlanResult {
    val estMin = estimatedMinutes(amount)
    val latestFinalDay = examDateEpochDay?.let { it - 7L }
    var warning: String? = null

    val intervals = if (latestFinalDay != null && firstPassDay + BASE_INTERVALS.last() > latestFinalDay) {
      val availableSpan = (latestFinalDay - firstPassDay).toInt()
      if (availableSpan < 4) {
        warning = if (availableSpan <= 0) {
          "Exam is less than 7 days away — compressed to immediate daily review."
        } else {
          "Exam window is tight ($availableSpan days before buffer) — intervals compressed."
        }
      }
      compressIntervals(BASE_INTERVALS, max(1, availableSpan))
    } else {
      BASE_INTERVALS
    }

    val rawDates = intervals.map { offset -> firstPassDay + offset }
    val loadMap = buildLoadMap(existingPendingReviews)
    val balancedDates = mutableListOf<Long>()
    val minAllowed = firstPassDay + 1L

    for ((index, targetDay) in rawDates.withIndex()) {
      val prevDay = balancedDates.lastOrNull() ?: firstPassDay
      val candidateDay = max(prevDay + 1L, targetDay)
      val chosen = chooseBalancedDay(
        targetDay = candidateDay,
        minDay = max(minAllowed, prevDay + 1L),
        maxDay = latestFinalDay ?: Long.MAX_VALUE,
        addedMinutes = estMin,
        dailyCapMin = dailyCapMin,
        loadMap = loadMap,
      )
      balancedDates.add(chosen)
      loadMap[chosen] = (loadMap[chosen] ?: 0) + estMin
    }

    // Also try shifting lower-priority existing reviews if target day still exceeds cap
    val reviews = balancedDates.mapIndexed { idx, dueDay ->
      val prevDay = if (idx == 0) firstPassDay else balancedDates[idx - 1]
      ReviewEntity(
        topicId = topic.id,
        dueDateEpochDay = dueDay,
        reviewNo = idx + 1,
        intervalDays = max(1, (dueDay - prevDay).toInt()),
        estimatedMinutes = estMin,
        tzOffsetSec = tzOffsetSec,
      )
    }

    return ScheduledPlanResult(reviewsToUpsert = reviews, warning = warning)
  }

  /**
   * Adjusts upcoming reviews (or schedules an extra review after #4 on HARD) when a review is rated.
   */
  fun applyRatingAndAdjustFuture(
    completedReview: ReviewEntity,
    rating: ReviewRating,
    completedDay: Long,
    remainingPendingForTopic: List<ReviewEntity>,
    topicTier: Tier,
    examDateEpochDay: Long?,
    dailyCapMin: Int,
    allOtherPendingReviews: List<ReviewEntity>,
    tzOffsetSec: Int,
  ): ScheduledPlanResult {
    val latestFinalDay = examDateEpochDay?.let { it - 7L }
    var warning: String? = null
    val multiplier = when (rating) {
      ReviewRating.HARD -> 0.5
      ReviewRating.OKAY -> 1.0
      ReviewRating.EASY -> 1.3
    }

    val loadMap = buildLoadMap(allOtherPendingReviews)
    val updatedReviews = mutableListOf<ReviewEntity>()

    if (remainingPendingForTopic.isEmpty()) {
      // Review #4 (or extra review) just completed
      if (completedReview.reviewNo >= 4 && rating == ReviewRating.HARD) {
        val rawTarget = completedDay + 7L
        val clampedTarget = if (latestFinalDay != null) minOf(rawTarget, latestFinalDay) else rawTarget
        val finalDay = max(completedDay + 1L, clampedTarget)
        if (latestFinalDay != null && rawTarget > latestFinalDay) {
          warning = "Extra review pulled earlier to stay 7 days before exam."
        }
        val balanced = chooseBalancedDay(
          targetDay = finalDay,
          minDay = completedDay + 1L,
          maxDay = latestFinalDay ?: Long.MAX_VALUE,
          addedMinutes = completedReview.estimatedMinutes,
          dailyCapMin = dailyCapMin,
          loadMap = loadMap,
        )
        updatedReviews.add(
          ReviewEntity(
            topicId = completedReview.topicId,
            trackId = completedReview.trackId,
            dueDateEpochDay = balanced,
            reviewNo = completedReview.reviewNo + 1,
            intervalDays = max(1, (balanced - completedDay).toInt()),
            estimatedMinutes = completedReview.estimatedMinutes,
            tzOffsetSec = tzOffsetSec,
          )
        )
      }
      return ScheduledPlanResult(updatedReviews, warning)
    }

    // Recompute future reviews from completedDay onward using rating multiplier on base step deltas
    val sortedFuture = remainingPendingForTopic.sortedBy { it.reviewNo }
    var anchorDay = completedDay
    for (future in sortedFuture) {
      val baseIdx = (future.reviewNo - 1).coerceIn(0, BASE_INTERVALS.lastIndex)
      val prevBase = if (baseIdx == 0) 0 else BASE_INTERVALS[baseIdx - 1]
      val baseDelta = max(1, BASE_INTERVALS[baseIdx] - prevBase)
      val adjustedDelta = max(1, (baseDelta * multiplier).roundToInt())
      var nextDay = anchorDay + adjustedDelta

      if (latestFinalDay != null && nextDay > latestFinalDay) {
        nextDay = max(anchorDay + 1L, latestFinalDay)
        warning = "Upcoming review compressed to stay at least 7 days before exam."
      }

      val balancedDay = chooseBalancedDay(
        targetDay = nextDay,
        minDay = anchorDay + 1L,
        maxDay = latestFinalDay ?: Long.MAX_VALUE,
        addedMinutes = future.estimatedMinutes,
        dailyCapMin = dailyCapMin,
        loadMap = loadMap,
      )
      loadMap[balancedDay] = (loadMap[balancedDay] ?: 0) + future.estimatedMinutes
      updatedReviews.add(
        future.copy(
          dueDateEpochDay = balancedDay,
          intervalDays = max(1, (balancedDay - anchorDay).toInt()),
        )
      )
      anchorDay = balancedDay
    }

    return ScheduledPlanResult(updatedReviews, warning)
  }

  /**
   * Rebalances pending reviews across +/- 1 day so daily caps aren't exceeded unnecessarily,
   * moving lower-priority topics (C before B before A) first.
   */
  fun rebalanceDayLoad(
    pendingReviews: List<ReviewEntity>,
    topicTierById: Map<Long, Tier>,
    dailyCapMin: Int,
    todayEpochDay: Long,
    examDateEpochDay: Long?,
  ): List<ReviewEntity> {
    if (dailyCapMin <= 0) return emptyList()
    val latestDay = examDateEpochDay?.let { it - 7L } ?: Long.MAX_VALUE
    val mutable = pendingReviews.toMutableList()
    val loadByDay = buildLoadMap(mutable)
    val changed = mutableListOf<ReviewEntity>()

    val overloadedDays = loadByDay.filter { (day, load) -> day >= todayEpochDay && load > dailyCapMin }.keys.sorted()
    for (day in overloadedDays) {
      var currentLoad = loadByDay[day] ?: 0
      val candidates = mutable.filter { it.dueDateEpochDay == day }
        .sortedByDescending { priorityRankForMove(topicTierById[it.topicId] ?: Tier.B) } // C first
      for (rev in candidates) {
        if (currentLoad <= dailyCapMin) break
        val plusOne = day + 1L
        val minusOne = day - 1L
        val target = listOf(plusOne, minusOne)
          .filter { it >= todayEpochDay && it <= latestDay }
          .firstOrNull { (loadByDay[it] ?: 0) + rev.estimatedMinutes <= dailyCapMin }
          ?: continue
        val idx = mutable.indexOfFirst { it.id == rev.id }
        if (idx >= 0) {
          val updated = rev.copy(dueDateEpochDay = target)
          mutable[idx] = updated
          changed.add(updated)
          loadByDay[day] = currentLoad - rev.estimatedMinutes
          loadByDay[target] = (loadByDay[target] ?: 0) + rev.estimatedMinutes
          currentLoad -= rev.estimatedMinutes
        }
      }
    }
    return changed
  }

  private fun priorityRankForMove(tier: Tier): Int = when (tier) {
    Tier.C -> 3
    Tier.B -> 2
    Tier.A -> 1
  }

  private fun compressIntervals(base: List<Int>, availableSpan: Int): List<Int> {
    val maxBase = base.last().toDouble()
    val result = mutableListOf<Int>()
    for ((idx, b) in base.withIndex()) {
      val scaled = ((b / maxBase) * availableSpan).roundToInt()
      val prev = result.lastOrNull() ?: 0
      val clamped = max(prev + 1, scaled).coerceAtMost(max(prev + 1, availableSpan - (base.size - 1 - idx)))
      result.add(minOf(clamped, max(1, availableSpan)))
    }
    return result
  }

  private fun buildLoadMap(reviews: List<ReviewEntity>): MutableMap<Long, Int> {
    val map = mutableMapOf<Long, Int>()
    for (r in reviews) {
      if (r.doneAtMillis == null) {
        map[r.dueDateEpochDay] = (map[r.dueDateEpochDay] ?: 0) + r.estimatedMinutes
      }
    }
    return map
  }

  private fun chooseBalancedDay(
    targetDay: Long,
    minDay: Long,
    maxDay: Long,
    addedMinutes: Int,
    dailyCapMin: Int,
    loadMap: Map<Long, Int>,
  ): Long {
    val clampedTarget = targetDay.coerceIn(minDay, maxOf(minDay, maxDay))
    val currentLoad = loadMap[clampedTarget] ?: 0
    if (dailyCapMin <= 0 || currentLoad + addedMinutes <= dailyCapMin) return clampedTarget

    val candidates = listOf(clampedTarget + 1L, clampedTarget - 1L)
      .filter { it >= minDay && it <= maxDay }
      .sortedBy { loadMap[it] ?: 0 }

    val bestAlt = candidates.firstOrNull { (loadMap[it] ?: 0) + addedMinutes <= dailyCapMin }
    if (bestAlt != null) return bestAlt

    // If both neighbors also exceed cap, pick the least loaded among target, +1, -1
    return (listOf(clampedTarget) + candidates).minByOrNull { loadMap[it] ?: 0 } ?: clampedTarget
  }
}
