package com.example

import com.example.data.db.ReviewEntity
import com.example.data.db.ReviewRating
import com.example.data.db.StudyAmount
import com.example.data.db.Tier
import com.example.data.db.TopicEntity
import com.example.domain.RevisionScheduler
import org.junit.Assert.*
import org.junit.Test

class RevisionSchedulerTest {

  private fun sampleTopic(id: Long = 1L, tier: Tier = Tier.A) = TopicEntity(
    id = id,
    systemId = 1L,
    name = "Rheumatic Heart Disease",
    tier = tier.name,
  )

  @Test
  fun `first pass schedules base intervals 1, 4, 9, 25`() {
    val firstDay = 20_000L
    val result = RevisionScheduler.scheduleAfterFirstPass(
      topic = sampleTopic(),
      firstPassDay = firstDay,
      amount = StudyAmount.MEDIUM,
      examDateEpochDay = null,
      dailyCapMin = 60,
      existingPendingReviews = emptyList(),
      topicTierById = mapOf(1L to Tier.A),
      tzOffsetSec = 10_800,
    )

    assertNull(result.warning)
    assertEquals(4, result.reviewsToUpsert.size)
    assertEquals(listOf(firstDay + 1, firstDay + 4, firstDay + 9, firstDay + 25), result.reviewsToUpsert.map { it.dueDateEpochDay })
    assertEquals(listOf(10, 10, 10, 10), result.reviewsToUpsert.map { it.estimatedMinutes })
  }

  @Test
  fun `estimated review minutes match light 5, medium 10, heavy 15`() {
    assertEquals(5, RevisionScheduler.estimatedMinutes(StudyAmount.LIGHT))
    assertEquals(10, RevisionScheduler.estimatedMinutes(StudyAmount.MEDIUM))
    assertEquals(15, RevisionScheduler.estimatedMinutes(StudyAmount.HEAVY))
  }

  @Test
  fun `rating hard halves next interval with min 1 day and adds extra 7d review after review 4`() {
    val doneDay = 20_000L
    val r1 = ReviewEntity(id = 1, topicId = 1, dueDateEpochDay = doneDay, reviewNo = 1, intervalDays = 1, estimatedMinutes = 10)
    val r2 = ReviewEntity(id = 2, topicId = 1, dueDateEpochDay = doneDay + 3, reviewNo = 2, intervalDays = 3, estimatedMinutes = 10)
    val r3 = ReviewEntity(id = 3, topicId = 1, dueDateEpochDay = doneDay + 8, reviewNo = 3, intervalDays = 5, estimatedMinutes = 10)
    val r4 = ReviewEntity(id = 4, topicId = 1, dueDateEpochDay = doneDay + 24, reviewNo = 4, intervalDays = 16, estimatedMinutes = 10)

    // Base delta from rev 1->2 is 3 days; 3 * 0.5 = 1.5 -> 2 days
    val hardAdj = RevisionScheduler.applyRatingAndAdjustFuture(
      completedReview = r1,
      rating = ReviewRating.HARD,
      completedDay = doneDay,
      remainingPendingForTopic = listOf(r2, r3, r4),
      topicTier = Tier.A,
      examDateEpochDay = null,
      dailyCapMin = 60,
      allOtherPendingReviews = emptyList(),
      tzOffsetSec = 10_800,
    )
    assertEquals(doneDay + 2, hardAdj.reviewsToUpsert.first().dueDateEpochDay)

    // Rating HARD on review 4 schedules an extra review 7 days later
    val extra = RevisionScheduler.applyRatingAndAdjustFuture(
      completedReview = r4,
      rating = ReviewRating.HARD,
      completedDay = doneDay,
      remainingPendingForTopic = emptyList(),
      topicTier = Tier.A,
      examDateEpochDay = null,
      dailyCapMin = 60,
      allOtherPendingReviews = emptyList(),
      tzOffsetSec = 10_800,
    )
    assertEquals(1, extra.reviewsToUpsert.size)
    assertEquals(5, extra.reviewsToUpsert.first().reviewNo)
    assertEquals(doneDay + 7, extra.reviewsToUpsert.first().dueDateEpochDay)
  }

  @Test
  fun `rating easy multiplies next interval by 1_3`() {
    val doneDay = 20_000L
    val r2 = ReviewEntity(id = 2, topicId = 1, dueDateEpochDay = doneDay, reviewNo = 2, intervalDays = 3, estimatedMinutes = 10)
    val r3 = ReviewEntity(id = 3, topicId = 1, dueDateEpochDay = doneDay + 5, reviewNo = 3, intervalDays = 5, estimatedMinutes = 10)
    val r4 = ReviewEntity(id = 4, topicId = 1, dueDateEpochDay = doneDay + 21, reviewNo = 4, intervalDays = 16, estimatedMinutes = 10)

    // Base delta rev 2->3 is 5 days; 5 * 1.3 = 6.5 -> 7 days
    val easyAdj = RevisionScheduler.applyRatingAndAdjustFuture(
      completedReview = r2,
      rating = ReviewRating.EASY,
      completedDay = doneDay,
      remainingPendingForTopic = listOf(r3, r4),
      topicTier = Tier.A,
      examDateEpochDay = null,
      dailyCapMin = 60,
      allOtherPendingReviews = emptyList(),
      tzOffsetSec = 10_800,
    )
    assertEquals(doneDay + 7, easyAdj.reviewsToUpsert.first().dueDateEpochDay)
  }

  @Test
  fun `exam date compresses final review to at least 7 days before exam`() {
    val firstDay = 20_000L
    val examDay = firstDay + 17L // buffer is firstDay + 10L; normal +25 exceeds it
    val result = RevisionScheduler.scheduleAfterFirstPass(
      topic = sampleTopic(),
      firstPassDay = firstDay,
      amount = StudyAmount.MEDIUM,
      examDateEpochDay = examDay,
      dailyCapMin = 60,
      existingPendingReviews = emptyList(),
      topicTierById = mapOf(1L to Tier.A),
      tzOffsetSec = 10_800,
    )

    assertEquals(4, result.reviewsToUpsert.size)
    assertTrue(result.reviewsToUpsert.last().dueDateEpochDay <= examDay - 7L)
  }

  @Test
  fun `load balancing shifts low priority C-tier review by 1 day when daily cap exceeded`() {
    val today = 20_000L
    val targetDay = today + 1L
    val aRev = ReviewEntity(id = 10, topicId = 1, dueDateEpochDay = targetDay, reviewNo = 1, intervalDays = 1, estimatedMinutes = 15)
    val cRev = ReviewEntity(id = 11, topicId = 2, dueDateEpochDay = targetDay, reviewNo = 1, intervalDays = 1, estimatedMinutes = 15)

    val moved = RevisionScheduler.rebalanceDayLoad(
      pendingReviews = listOf(aRev, cRev),
      topicTierById = mapOf(1L to Tier.A, 2L to Tier.C),
      dailyCapMin = 20,
      todayEpochDay = today,
      examDateEpochDay = null,
    )

    assertEquals(1, moved.size)
    assertEquals(11L, moved.first().id) // C-tier moved first
    assertEquals(targetDay + 1L, moved.first().dueDateEpochDay)
  }
}
