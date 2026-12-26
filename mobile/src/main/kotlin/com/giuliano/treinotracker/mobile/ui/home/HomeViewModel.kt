package com.giuliano.treinotracker.mobile.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.shared.WorkoutAnalytics
import com.giuliano.treinotracker.shared.WorkoutDay
import com.giuliano.treinotracker.shared.WorkoutSession
import com.giuliano.treinotracker.shared.suggestedFor
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LastSessionSummary(
    val workoutName: String,
    val startedAtEpochMs: Long,
    val durationMs: Long,
    val volumeKg: Double,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    /** Treino de hoje ou, sem treino hoje, o próximo da semana. */
    val featuredDay: WorkoutDay? = null,
    val isFeaturedToday: Boolean = false,
    val otherDays: List<WorkoutDay> = emptyList(),
    val activeSession: WorkoutSession? = null,
    val lastSession: LastSessionSummary? = null,
)

class HomeViewModel(
    private val repository: WorkoutRepository,
    private val currentDayOfWeek: () -> Int = { LocalDate.now().dayOfWeek.value },
) : ViewModel() {

    private val today = MutableStateFlow(currentDayOfWeek())
    private val openWorkoutChannel = Channel<Long>(Channel.BUFFERED)

    /** Ids de sessão cuja tela de execução deve ser aberta. */
    val openWorkout = openWorkoutChannel.receiveAsFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeWorkoutDays(),
        repository.observeActiveSession(),
        repository.observeCompletedSessions(),
        today,
    ) { days, active, completed, dayOfWeek ->
        val activeDays = days.filter { it.isActive }
        val featured = days.suggestedFor(dayOfWeek)
        HomeUiState(
            isLoading = false,
            featuredDay = featured,
            isFeaturedToday = featured?.dayOfWeek == dayOfWeek,
            otherDays = activeDays.filter { it.id != featured?.id },
            activeSession = active,
            lastSession = completed.firstOrNull()?.let { summarize(it) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Atualiza o dia atual, para quando o app volta ao primeiro plano em outra data. */
    fun refreshToday() {
        today.value = currentDayOfWeek()
    }

    /** Com um treino em andamento, abre o próprio em vez de iniciar outro. */
    fun startWorkout(workoutDayId: Long) {
        viewModelScope.launch {
            openWorkoutChannel.send(repository.startSession(workoutDayId).id)
        }
    }

    fun resumeWorkout() {
        val session = uiState.value.activeSession ?: return
        openWorkoutChannel.trySend(session.id)
    }

    private suspend fun summarize(session: WorkoutSession) = LastSessionSummary(
        workoutName = session.workoutDayName,
        startedAtEpochMs = session.startedAtEpochMs,
        durationMs = (session.finishedAtEpochMs ?: session.startedAtEpochMs) -
            session.startedAtEpochMs,
        volumeKg = WorkoutAnalytics.calculateSessionVolume(
            repository.getSetsForSession(session.id),
        ),
    )
}
