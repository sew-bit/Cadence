package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.db.Tier
import com.example.ui.ActiveSheet
import com.example.ui.CadenceViewModel
import com.example.ui.TodayScreen
import com.example.ui.components.LockScreen
import com.example.ui.sheets.*
import com.example.ui.theme.CadenceTheme

class MainActivity : FragmentActivity() {
  @OptIn(ExperimentalMaterial3Api::class)
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: CadenceViewModel = viewModel()
      val state by viewModel.uiState.collectAsStateWithLifecycle()
      val snackbarHostState = remember { SnackbarHostState() }

      LaunchedEffect(state.screenPrivacySecure) {
        if (state.screenPrivacySecure) {
          window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
          )
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      // Request POST_NOTIFICATIONS cleanly on Android 13+
      val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
      )
      LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          val granted = ContextCompat.checkSelfPermission(
            this@MainActivity,
            Manifest.permission.POST_NOTIFICATIONS,
          ) == PackageManager.PERMISSION_GRANTED
          if (!granted) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }
      }

      LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
          snackbarHostState.showSnackbar(msg)
          viewModel.clearSnackbar()
        }
      }

      CadenceTheme(themeMode = state.themeMode) {
        if (state.isLocked) {
          LockScreen(
            biometricEnabled = state.biometricEnabled,
            onVerifyPin = viewModel::unlockWithPin,
            onBiometricSuccess = viewModel::unlockWithBiometric,
          )
        } else {
          Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
          ) { innerPadding ->
            Box(
              modifier = Modifier.fillMaxSize().padding(innerPadding),
              contentAlignment = Alignment.TopCenter,
            ) {
              TodayScreen(
                state = state,
                onOpenSheet = viewModel::openSheet,
                onToggleFocusTimer = viewModel::startOrToggleFocusTimer,
                onResetFocusTimer = viewModel::resetFocusTimer,
                onDismiss90MinCheck = viewModel::dismiss90MinCheck,
                onSaveMoodQuickLog = viewModel::logMood,
              )
            }

            if (state.activeSheet != ActiveSheet.None) {
              BackHandler { viewModel.closeSheet() }
              val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
              ModalBottomSheet(
                onDismissRequest = viewModel::closeSheet,
                sheetState = sheetState,
              ) {
                when (val sheet = state.activeSheet) {
                  ActiveSheet.None -> Unit
                  ActiveSheet.MasterList -> MasterListSheet(
                    state = state,
                    onAddTopic = viewModel::addTopic,
                    onUpdateTopic = viewModel::updateTopic,
                    onSplitTopic = viewModel::splitTopic,
                    onMergeTopics = viewModel::mergeTopics,
                    onImportMasterList = viewModel::importMasterList,
                    onExportMasterListJson = viewModel::exportMasterListJson,
                    onSelectTopicToLog = { topicId ->
                      viewModel.openSheet(ActiveSheet.StudyLog(topicId))
                    },
                    onClose = viewModel::closeSheet,
                  )
                  is ActiveSheet.StudyLog -> StudyLogSheet(
                    state = state,
                    preselectedTopicId = sheet.preselectedTopicId,
                    onLogSession = viewModel::logStudySession,
                    onParkTopic = { topic -> viewModel.updateTopic(topic.copy(parked = true)) },
                    onReTierTopic = { topic, tier -> viewModel.updateTopic(topic.copy(tier = tier.name)) },
                    onClose = viewModel::closeSheet,
                  )
                  is ActiveSheet.Revision -> RevisionSheet(
                    state = state,
                    initialReviewId = sheet.reviewId,
                    onCompleteReview = viewModel::completeReview,
                    onClose = viewModel::closeSheet,
                  )
                  ActiveSheet.SleepLog -> SleepLogSheet(
                    state = state,
                    onSaveSleep = viewModel::saveSleepLog,
                    onAddNap = viewModel::addNap,
                    onDeleteNap = viewModel::deleteNap,
                    onClose = viewModel::closeSheet,
                  )
                  ActiveSheet.Exercise -> ExerciseSheet(
                    state = state,
                    onToggleTimer = viewModel::toggleExerciseTimer,
                    onResetTimer = viewModel::resetExerciseTimer,
                    onLogExercise = viewModel::logExercise,
                    onClose = viewModel::closeSheet,
                  )
                  ActiveSheet.Pause -> PauseSheet(
                    state = state,
                    onToggleTimer = viewModel::togglePauseTimer,
                    onResetTimer = viewModel::resetPauseTimer,
                    onSaveUrge = viewModel::logUrge,
                    onOpenLapseReview = { viewModel.openSheet(ActiveSheet.LapseReview) },
                    onOpenStudyQuick = {
                      val target = if (state.dueTodayReviews.isNotEmpty()) ActiveSheet.Revision(state.dueTodayReviews.first().id)
                      else ActiveSheet.StudyLog(state.nextBestTopic?.id)
                      viewModel.openSheet(target)
                    },
                    onOpenEnglishQuick = { viewModel.openSheet(ActiveSheet.English) },
                  )
                  ActiveSheet.LapseReview -> LapseReviewSheet(
                    onSaveLapse = viewModel::logLapseReview,
                  )
                  is ActiveSheet.Avoidance -> AvoidanceSheet(
                    state = state,
                    topicId = sheet.topicId,
                    onSaveAvoidance = viewModel::logAvoidance,
                  )
                  ActiveSheet.ProgressAndInsights -> ProgressAndInsightsSheet(
                    state = state,
                    onClose = viewModel::closeSheet,
                  )
                  ActiveSheet.English -> EnglishSheet(
                    state = state,
                    onLogTask = viewModel::logEnglishTask,
                    onAddVocab = viewModel::addVocabCard,
                    onReviewVocab = viewModel::reviewVocabCard,
                  )
                  ActiveSheet.WeeklyReview -> WeeklyReviewSheet(
                    state = state,
                    onSaveWeeklyReview = viewModel::saveWeeklyReview,
                  )
                  ActiveSheet.Settings -> SettingsSheet(
                    state = state,
                    onUpdateSetting = viewModel::updateSetting,
                    onUpdateExamSetting = viewModel::updateExamSettings,
                    onSetPin = viewModel::setPin,
                    onRemovePin = viewModel::removePin,
                    onSetBiometric = viewModel::setBiometricEnabled,
                    onExportBackup = viewModel::exportBackupBytes,
                    onRestoreBackup = viewModel::restoreBackupBytes,
                    onShowMessage = viewModel::showMessage,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
