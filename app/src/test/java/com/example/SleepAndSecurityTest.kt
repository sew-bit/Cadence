package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.CadenceDatabase
import com.example.data.db.NapEntity
import com.example.data.db.NightInterruptionEntity
import com.example.data.db.SeedLoader
import com.example.data.db.SleepEntryEntity
import com.example.domain.SleepCalculator
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SleepAndSecurityTest {

  @Test
  fun `sleep calculation across midnight in Africa_Addis_Ababa handles onset, interruption, and naps`() {
    val addis = ZoneId.of("Africa/Addis_Ababa")
    val day = LocalDate.of(2026, 11, 30)
    val bedtime = LocalDateTime.of(day.minusDays(1), LocalTime.of(23, 15)).atZone(addis).toInstant().toEpochMilli()
    val wake = LocalDateTime.of(day, LocalTime.of(6, 45)).atZone(addis).toInstant().toEpochMilli()

    val entry = SleepEntryEntity(
      id = 1L,
      dateEpochDay = day.toEpochDay(),
      bedtimeEpochMillis = bedtime,
      sleepOnsetMin = 20,
      wakeTimeEpochMillis = wake,
      quality = 4,
      createdAtMillis = wake,
      tzOffsetSec = 10_800,
    )
    val interruption = NightInterruptionEntity(
      id = 1L,
      sleepEntryId = 1L,
      approxTimeEpochMillis = LocalDateTime.of(day, LocalTime.of(2, 30)).atZone(addis).toInstant().toEpochMilli(),
      minutes = 15,
      reason = "Bathroom",
    )
    val nap = NapEntity(
      id = 1L,
      dateEpochDay = day.toEpochDay(),
      startEpochMillis = LocalDateTime.of(day, LocalTime.of(13, 30)).atZone(addis).toInstant().toEpochMilli(),
      endEpochMillis = LocalDateTime.of(day, LocalTime.of(13, 55)).atZone(addis).toInstant().toEpochMilli(),
      durationMinutes = 25,
    )

    val summary = SleepCalculator.summarizeNight(entry, listOf(interruption), listOf(nap))
    // 23:15 -> 06:45 = 7h30m = 450m in bed
    assertEquals(450, summary.timeInBedMinutes)
    // 450 - 20 onset - 15 interruption = 415m night sleep
    assertEquals(415, summary.estimatedNightSleepMinutes)
    // 415 + 25 nap = 440m 24h total
    assertEquals(440, summary.total24hSleepMinutes)
  }

  @Test
  fun `bedtime consistency wraps cleanly across midnight`() {
    val addis = ZoneId.of("Africa/Addis_Ababa")
    val d1 = LocalDate.of(2026, 11, 29)
    val d2 = LocalDate.of(2026, 11, 30)
    val t1 = LocalDateTime.of(d1, LocalTime.of(23, 50)).atZone(addis).toInstant().toEpochMilli()
    val t2 = LocalDateTime.of(d2, LocalTime.of(0, 10)).atZone(addis).toInstant().toEpochMilli()

    val m1 = SleepCalculator.epochMillisToMinutesFromMidnight(t1, addis, anchorNoonWrap = true)
    val m2 = SleepCalculator.epochMillisToMinutesFromMidnight(t2, addis, anchorNoonWrap = true)
    // 23:50 = 1430, 00:10 = 1450 -> SD = 10 min (not ~710 min!)
    val sd = SleepCalculator.standardDeviation(listOf(m1, m2))
    assertEquals(10, sd)
  }

  @Test
  fun `pin hashing and encrypted backup roundtrip succeed and reject wrong passphrase`() {
    val salt = KeystoreCryptoManager.generateSaltHex()
    val hash = KeystoreCryptoManager.hashPin("4829", salt)
    assertTrue(KeystoreCryptoManager.verifyPin("4829", salt, hash))
    assertFalse(KeystoreCryptoManager.verifyPin("1234", salt, hash))

    val secretJson = """{"systems":[{"name":"Cardiovascular"}]}""".toByteArray(Charsets.UTF_8)
    val encrypted = KeystoreCryptoManager.encryptBackup(secretJson, "strong-passphrase-123")
    val decrypted = KeystoreCryptoManager.decryptBackup(encrypted, "strong-passphrase-123")
    assertArrayEquals(secretJson, decrypted)

    val wrong = runCatching { KeystoreCryptoManager.decryptBackup(encrypted, "wrong-pass") }
    assertTrue(wrong.isFailure)
  }

  @Test
  fun `seed loader populates 9 internal medicine systems and default exercise prompts`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = CadenceDatabase.buildInMemoryForTest(context)
    try {
      val dao = db.dao()
      SeedLoader.seedIfEmpty(context, dao)
      val systems = dao.getSystemsOnce()
      val topics = dao.getTopicsOnce()
      val prompts = dao.getExercisePromptsOnce()

      assertEquals(9, systems.size)
      assertTrue(topics.size >= 50)
      assertEquals(7, prompts.size)
    } finally {
      db.close()
    }
  }
}
