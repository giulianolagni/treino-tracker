package com.giuliano.treinotracker.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.giuliano.treinotracker.wear.device.PartialWakeGuard
import com.giuliano.treinotracker.wear.device.VibratorRestAlert
import com.giuliano.treinotracker.wear.ui.WearActions
import com.giuliano.treinotracker.wear.ui.WearApp

class MainActivity : ComponentActivity() {

    private val viewModel: WearWorkoutViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as WearApplication
                WearWorkoutViewModel(
                    client = app.dataRepository,
                    alert = VibratorRestAlert(app),
                    wakeGuard = PartialWakeGuard(app),
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val actions = WearActions(
            startWorkout = viewModel::startTodayWorkout,
            adjustWeight = viewModel::adjustWeight,
            adjustReps = viewModel::adjustReps,
            completeSet = viewModel::completeSet,
            addRestTime = viewModel::addRestTime,
            skipRest = viewModel::skipRest,
        )
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            WearApp(state, actions)
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppOpened()
    }
}
