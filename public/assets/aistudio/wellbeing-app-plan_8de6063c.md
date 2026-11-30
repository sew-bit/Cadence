# Offline Android Life-Improvement App: Build Plan

Hand this document to an AI coding assistant. It describes one private, offline Android app that helps one user (a physician preparing for the Ethiopian internal medicine exam) build better habits. Everything here came from a long design discussion. Where something is a judgment call and not an established fact, it says so.

---

## 1. Purpose and principles

**Goal:** a single-window, offline app that supports six areas, in this order of importance:

| Rank | Area | Importance | Difficulty |
|---|---|---|---|
| 1 | Sleep | Highest, since it drives the other areas | Medium (cannot directly control falling asleep) |
| 2 | Phone limit | Very high | Lowest (enforced externally) |
| 3 | Study and concentration | High (exam) | High |
| 4 | Compulsive-behavior control | Medium-high (many triggers vanish when sleep and phone are fixed) | Hardest |
| 5 | Exercise | Medium | Medium |
| 6 | English proficiency | Lowest urgency | Low, consistency only |

(These rankings are the design discussion's judgment, not measured data. The app's own logs should eventually replace them.)

**Design principles**
- **Single window.** One scrollable "Today" screen. Everything else opens as a bottom sheet. Maximum 2 taps from opening the app to the next action.
- **Semi-structured, not rigid.** The user reads what they want, in the amounts they want. The app records it and schedules repetition. No fixed reading lists or durations.
- **Add one layer at a time.** Start with 3 daily priorities, unlock the rest in later weeks. Overhauls fail when everything starts at once.
- **No shame mechanics.** No streak counters that reset to zero. Lapses get a non-judgmental review.
- **Quiet by default.** Notification cap per day and quiet hours, so the app does not become another source of avoidance.
- **Private.** Offline, encrypted, neutral naming.

**Out of scope:** phone-usage limiting and sleep-time phone lockdown. These are already enforced by a separate preset phone-blocker app with time limits. This app does not need to replicate them. It only logs sleep.

---

## 2. Technical requirements

- **Platform:** Android, Kotlin, Jetpack Compose, Material 3.
- **Architecture:** single activity, MVVM, repository layer, Kotlin coroutines and Flow.
- **Storage:** Room database encrypted with SQLCipher. Key held in the Android Keystore.
- **Offline:** do not declare the INTERNET permission.
- **Scheduling and reminders:** WorkManager for daily jobs, AlarmManager exact alarms (`SCHEDULE_EXACT_ALARM`) for time-critical reminders, a boot receiver to reschedule after reboot, and a guide screen for battery-optimization exemption. Test against Doze mode.
- **Notifications:** one channel per type (revision, exercise, sleep, weekly review) so each can be muted separately. Daily cap and quiet hours (see section 7).
- **Security and privacy:**
  - PIN or biometric lock on launch.
  - `FLAG_SECURE` to hide content from screenshots and the recents screen.
  - Neutral app name and icon (a generic wellbeing app).
  - Neutral identifiers in code, UI and notifications for the sensitive module: call it **Pause** or **urge_control**, never anything explicit. Notification text must never reveal sensitive content.
  - Local export and import (encrypted file) so data survives a phone change.
- **Backup:** disable automatic cloud backup for the database (`android:allowBackup="false"`), and rely on manual encrypted export.

---

## 3. Screen structure

### 3.1 Today (the main and only window)
Top to bottom:
1. Header: date, current phase (for example "Week 1: sleep"), and "done today X/3".
2. **Now card:** one card that changes by time of day.
   - Morning: log wake time, then a 10-minute movement prompt.
   - Daytime: next best topic suggestion and "Start focus block".
   - Evening: check-in and wind-down reminder.
3. **Today's three** (phase 1): wake on time, one focus block, move 10 minutes. Later phases add more rows.
4. **Tomorrow peek:** a collapsible card listing tomorrow's scheduled revisions and an estimated total time.
5. **Pause button:** always visible, neutral label ("Pause: ride out an urge").
6. **Avoiding? button:** opens the avoidance flow (section 5.9).
7. **Quick log:** mood chips, urge slider 0 to 10, "Had a lapse? Quick review".
8. **Progress card:** coverage and pace forecast (section 5.5).
9. **Week strip:** dots per day showing priorities completed, with no streak counter.
10. Locked section ("Unlocks later") in early weeks.

### 3.2 Bottom sheets (overlays, no navigation)
Master list, log study session, revision session with rating, Pause timer, Avoidance flow, Lapse review, Sleep log, Exercise timer, English task, Weekly review, Settings.

---

## 4. Phasing

| Phase | Weeks | Focus | Unlocked features |
|---|---|---|---|
| MVP | build first | Master list, session logging, scheduler, reminders, tomorrow peek, exercise prompts, sleep log | Today screen with 3 priorities |
| 1 | Week 1 | Sleep and wake consistency, movement | Sleep log, exercise prompts |
| 2 | Week 2 | Study engine | Revision scheduler, rabbit-hole guard, progress |
| 3 | Week 3 | Urge and avoidance tools, insights | Pause, Avoiding button, trigger log, correlations |
| 4 | Week 4 | English and weekly review | English module, weekly review screen |

The user can unlock features early in Settings. Build the MVP and phase 1 to 2 first.

---

## 5. Modules in detail

### 5.1 Master list (exam topics)
- Hierarchy: **System, then Topic, then three tracks**:
  - **Core knowledge**
  - **Approach** (how to approach a presentation or problem)
  - **Practical/physical** (spot diagnoses, short cases, long cases, viva skills)
- Each topic has a **priority tier**:
  - **A** = must-know, high exam yield
  - **B** = important
  - **C** = low yield
- Each topic has a **status**: not started, first pass, revised 1×, 2×, 3×, 4×.
- The nine core systems of internal medicine should be seeded (cardiovascular, respiratory, gastroenterology and hepatology, renal, endocrine, hematology and oncology, rheumatology and immunology, infectious disease, neurology). Seed data should ship as a JSON file the user can edit and re-import.
- **Tiers are a starting draft** and must be reviewed by the user against past exam papers.
- The user can add, edit, re-tier, split or merge topics, and park topics.
- An import feature is useful: a CSV or JSON file of systems, topics, tracks and tiers.

### 5.2 Flexible session logging
- Three taps: pick the topic, pick the track(s), pick the amount (light, medium, heavy). Minutes are optional.
- No required duration or fixed reading list.
- Logging a first-pass session creates the revision schedule (section 5.3).
- An optional one-line note for gaps ("review the diagnostic criteria").

### 5.3 Revision scheduler
Based on retrieval practice with expanding intervals. The unit of revision is a whole topic, not a single fact.

**Revision method shown to the user at each review:**
1. Close the material and recall the topic from a blank page using headings (definition, causes, features, investigations, management, complications).
2. Check against the source and mark gaps.
3. Do 2 to 3 application questions (short case or viva-style).
4. Rate the revision.

**Default schedule after first pass:** reviews 1 to 4 at roughly day 1, day 3 to 4, day 8 to 10, and day 21 to 30. Base intervals in days: `[1, 4, 9, 25]`.

**Rating adjustment** after each review (hard, okay, easy):
- Hard: next interval multiplied by 0.5 (minimum 1 day). If hard on review 4, add an extra review about 7 days later.
- Okay: unchanged.
- Easy: next interval multiplied by about 1.3.
- Recall below roughly 70% should be rated hard.

**Constraints:**
- **Exam date (optional setting):** the final review should fall at least about 7 days before the exam. Compress intervals if needed, and warn if a topic cannot fit.
- **Load balancing:** if a day exceeds the daily revision time cap, move the lowest-priority reviews by plus or minus 1 day.
- **Estimated time per review** by amount: light 5 min, medium 10 min, heavy 15 min.
- **Reviews come first** in the day, and the revision should take no more than about 30 to 40% of study time.
- **New topics:** suggest 1 to 3 per day.

**Reminders:**
- Evening before: "Tomorrow: N revisions, about M min."
- Morning of: a notification on the day, and one more if still undone by a set time.
- **Tomorrow peek card** on the Today screen.

### 5.4 Rabbit-hole guard
Prevents drifting into low-yield material while high-yield must-knows are undone.
- **Next best topic suggestion:** the highest-tier topic not yet started (A before B before C), with the user's recent system focus as a tiebreak.
- **Soft nudge, not a block:** when the user opens or logs a C-tier topic while A-tier topics remain, show "N A-tier topics are untouched. Continue or park this?" Choices: continue, park for later, or re-tier.
- **Time check:** after about 90 minutes on one topic, ask "Is this still A-tier material?"
- **Parking list:** parked topics can be reviewed after the A and B tiers are covered.

### 5.5 Progress and motivation (part of study)
- **Coverage per system:** percentage of topics at first pass or beyond, by tier (A, B, C).
- **Revision depth:** how many topics have reached review 2, 3 and 4.
- **Pace forecast:** "At the current pace, all A-tier topics are covered by [date]." Compute from the rolling 14-day average of new topics per day, and label it clearly as an estimate.
- **Reviews on time:** percentage completed on or before the due date.
- **Rating trend:** share of "easy" over time, as a sign of improving retention.
- **Weekly summary** feeds the weekly review (section 5.11).
- No streak counters. Frame progress as cumulative ("34 of 80 A-tier topics covered").

### 5.6 Exercise
- **Goal:** about 150 minutes a week of moderate activity plus 2 strength sessions (general guideline).
- **Minimum viable habit:** 10 minutes right after waking, with the same cue each day. Solo Muay Thai drills count as sessions.
- **Tiny prompts (maximum 2 a day):** short, varied motivational lines plus a concrete micro-task, for example "3 pushups, then stop if you want." Rotation: pushups, squats, sit-ups, 30-second plank, wall sit, shadow-boxing round, a 5-minute walk.
- **Cues:** after waking, and as a 2-minute break between study blocks.
- **Auto-progression:** after several easy days, raise reps by 1 to 2. Skip the prompt on days the user has already moved.
- **Logging:** one tap to record a session (type and minutes optional).
- **Measure:** sessions per week, not performance.

### 5.7 Sleep log
Enforcement of bedtime and phone use is external. The app only records sleep.

**Inputs (all quick, optional where marked):**
- **Main sleep:** bedtime (lights out), wake time, optional sleep-onset estimate, quality 1 to 5.
- **Naps:** any number per day. Each has a start time and an end time (or duration).
- **Night interruptions:** any number per night. Each has the approximate time and duration in minutes. Optional reason tag (noise, bathroom, wake with thoughts, other).

**Derived values:**
- Time in bed = wake time minus bedtime.
- Estimated night sleep = time in bed minus sleep-onset delay minus total interruption minutes.
- Total sleep over 24 hours = night sleep plus naps.
- Wake-time consistency (standard deviation over the last 7 days) and bedtime consistency.
- 7-day and 30-day averages.

**Behavior:**
- **Morning prompt:** "Log last night" (time pickers prefilled with the target times, adjustable with a stepper).
- **Nap quick-add** button at any time.
- **Wind-down reminder** at a user-set time (default 30 minutes before the target bedtime).
- **Fixed wake time** is the key target (set in Settings, with a weekend option).
- **Simple sleep hygiene tips** surfaced occasionally: morning daylight, caffeine cutoff about 8 hours before bed, if awake more than 20 minutes get up and do something dull.

### 5.8 Pause (urge control) module
A neutral-labelled tool for compulsive-urge moments. Based on urge surfing, CBT and ACT.
- **Always-available button** that opens a sheet with a 10-minute timer and 3 to 4 redirects: 20 pushups, flashcard review, a short walk, a 5-minute English task.
- **After the timer:** "Did the urge pass?" (yes, partly, no), and optional trigger tag (boredom, stress, loneliness, tiredness, late-night, other).
- **Urge slider** in the quick log (0 to 10) for before and after ratings.
- **Lapse review (no-shame, 4 questions):** What led up to it? What was the trigger? What will I change? What is my next if-then plan? A lapse is recorded as a data point and does not reset any counter. Use language like "days since last lapse" alongside "urges resisted" and "lapse-free percentage this month", never a single punishing streak.
- **Insights (phase 3):** weekly patterns on time of day, triggers, sleep hours before, and mood. Correlations computed on-device after about 3 weeks of data.
- **Safety prompt:** if distress, repeated lapses with low mood, or unmanageable urges persist, show a gentle suggestion to talk to a clinician or therapist. Do not diagnose.
- Evidence note: compulsive sexual behavior is recognized in ICD-11 but not DSM-5. Best-supported approaches are CBT and ACT, stimulus control and sleep. Claims about testosterone or "superpowers" from abstinence are not supported, so do not include them.

### 5.9 Avoidance flow ("I'm avoiding" button)
A 1-minute guided flow when the user notices they are not studying. It combines several methods.

1. **CBT four-part grid:**
   - **Thought:** what am I telling myself? (chips plus free text)
   - **Feeling:** anxious, bored, overwhelmed, tired, other.
   - **Body:** tension, restlessness, heaviness, other.
   - **Behavior:** what did I do instead?
2. **Balanced thought:** a prompt to write a more realistic version of the thought.
3. **Task shrinking:** offer to cut the task to a 5-minute first step ("Open topic X and write only the headings").
4. **Implementation intention builder:** "If [cue: time or place], then I will [first step]." Saved as a reusable plan with an optional reminder.
5. **Behavioral activation option:** start the 5-minute step now, then decide whether to continue.
6. **ACT alternative prompt (optional):** name the thought ("I'm having the thought that I'll fail"), note the feeling, and take one values-based action anyway.
7. **Self-compassion line:** a short non-critical statement to reduce the shame and avoidance loop.

**Insights:** frequency by time of day, topic, preceding sleep, and the top thought or feeling.
**Safety note:** if avoidance is constant, spans everything, or comes with low mood, poor concentration or loss of interest despite good sleep, recommend a clinical review.

### 5.10 English proficiency (phase 4)
- **Daily 15-minute speaking task:** shadowing a short clip (30 to 60 seconds), repeating aloud, and recording.
- **Vocabulary:** 5 to 10 words a day learned in sentences, added to the spaced-repetition scheduler as simple cards.
- **Listening:** 20 to 30 minutes of material slightly above the user's level (for example medical talks).
- **Weekly:** a 2-minute recorded talk compared with last week's, and one real conversation or written paragraph.
- Keep it lightweight and fold vocabulary into the daily review flow.

### 5.11 Weekly review (5 minutes)
A single guided sheet shown once a week (default Sunday evening, adjustable). Mostly auto-filled.

**Auto-generated summary:**
- Priorities completed per day.
- Sleep: average sleep, wake-time consistency, naps, number of night interruptions.
- Exercise: sessions against the weekly target.
- Study: topics studied, A-tier coverage change, reviews done on time, rating trend, pace forecast.
- Avoidance entries: count, most common thought and feeling.
- Urge log: urges, urges resisted, lapses (neutral wording), common triggers.

**Reflection prompts (short text or chips):**
1. What worked this week?
2. What got in the way?
3. Choose one rule to change next week (examples: move wake time, shorten focus block, change the exercise cue).
4. Set next week's single focus.

Stored in a `weekly_reviews` table. Show the last 4 reviews for comparison.

### 5.12 Quick log
Mood chips (low, okay, good, stressed), urge slider 0 to 10, optional note. Feeds insights and the weekly review.

---

## 6. Data schema (Room)

```
system(id, name, order)
topic(id, system_id, name, tier[A|B|C], status, parked, notes)
track(id, topic_id, type[core|approach|practical])
study_session(id, topic_id, track_ids, amount[light|medium|heavy], minutes?, note, created_at)
review(id, topic_id, track_id?, due_date, done_at?, rating[hard|okay|easy]?, review_no, interval_days)
exam_setting(id, exam_date?, daily_review_cap_min)

sleep_entry(id, date, bedtime, sleep_onset_min?, wake_time, quality[1-5], created_at)
nap(id, date, start, end_or_minutes)
night_interruption(id, sleep_entry_id, approx_time, minutes, reason?)

exercise_session(id, date, type, minutes?, created_at)
exercise_prompt(id, text, type, reps_base, reps_current)

urge_log(id, ts, urge_before, urge_after?, redirect_used?, passed[yes|partly|no], trigger?)
lapse_review(id, ts, led_up_to, trigger, change, next_if_then)
avoidance_entry(id, ts, thought, feeling, body, behavior, balanced_thought, first_step, if_then?)
if_then_plan(id, cue, action, reminder_time?, active)
mood_log(id, ts, mood, urge_level?, note)

english_task(id, date, type, minutes?, note)
vocab_card(id, term, example_sentence, next_due?, interval_days)

weekly_review(id, week_start, summary_json, worked, obstacles, rule_change, next_focus)
settings(key, value)   // wake_time, bedtime_target, quiet_hours, notif_cap, phase, pin_hash, etc.
```

Notes: index `review.due_date` and `review.done_at`. Store times as epoch millis plus a timezone offset. The user's timezone is Africa/Addis_Ababa (UTC+3), and the app should handle timezone changes.

---

## 7. Notifications

| Type | When | Notes |
|---|---|---|
| Revision (eve) | Evening before, user-set time | "Tomorrow: N revisions, about M min" |
| Revision (day) | Morning, plus one follow-up if undone | |
| Exercise | Up to 2 a day, after waking and between study blocks | Skip if exercise already logged |
| Sleep | Wind-down reminder, morning "log last night" | |
| Weekly review | Weekly, user-set time | |
| If-then plans | At user-set cues | |

- **Daily cap** (default 5) and **quiet hours** (default 22:30 to wake time).
- Neutral wording, no sensitive content in any notification.
- Reminders must survive reboot, Doze and app updates.

---

## 8. Build order

1. Project setup, encrypted Room database, PIN/biometric lock, theming (light and dark).
2. Master list with seed data and import.
3. Session logging and the revision scheduler with ratings.
4. Notifications (eve, day, tomorrow peek), reboot-safe.
5. Today screen with Now card, three priorities, week strip.
6. Sleep log (main sleep, naps, interruptions) and derived stats.
7. Exercise prompts and logging.
8. Rabbit-hole guard and progress/pace forecast.
9. Pause module, lapse review, and the avoidance flow.
10. Quick log, insights, weekly review.
11. English module.
12. Export and import, settings, battery-optimization guide, tests.

**Testing priorities:** scheduler logic (unit tests for interval and rating adjustment, exam-date compression, load balancing), notification reliability across reboot and Doze, sleep calculations across midnight and timezone changes, and database encryption.

---

## 9. Open questions to confirm with the user
- Exact exam date (currently postponed and unknown), and the format of the exam sections.
- Preferred wake time, bedtime, quiet hours, and notification cap.
- Whether the "four-part" avoidance grid should be exactly thought, feeling, body, behavior (assumed).
- The A/B/C tiers and topic list, to be checked against past papers.
- Whether an optional manual accountability summary (shared weekly with a trusted person) is wanted. It would conflict with the strict offline design, so it would have to be exported manually.

---

## 10. Honest caveats
- Importance and difficulty rankings, interval values and tier assignments are judgments, not measured. Use the app's own logs to adjust them after about 3 weeks.
- This app is a self-help tool, not treatment. The app should recommend professional help when appropriate (persistent low mood, unmanageable urges, constant avoidance).

---

## 11. Prompt to paste into the builder AI

> Build the offline Android app described in this document using Kotlin, Jetpack Compose, Room with SQLCipher, and WorkManager/AlarmManager. Start with the MVP and phase 1 to 2 scope (section 4 and the build order in section 8). Implement the single-window Today screen with bottom sheets, the revision scheduler (section 5.3) with unit tests, reboot-safe notifications, and the sleep log with naps and night interruptions (section 5.7). Use neutral naming for the Pause module in code and UI. Do not request the INTERNET permission. Ask me before changing any rule in sections 5.3, 5.7 or 5.8.
