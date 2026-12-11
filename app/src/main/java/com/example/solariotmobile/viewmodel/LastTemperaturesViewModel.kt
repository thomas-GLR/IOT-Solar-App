package com.example.solariotmobile.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.solariotmobile.R
import com.example.solariotmobile.data.AggregationType
import com.example.solariotmobile.data.TemperatureDto
import com.example.solariotmobile.repository.TemperatureStream
import com.example.solariotmobile.repository.TemperaturesRepository
import com.example.solariotmobile.repository.Unauthorized
import com.example.solariotmobile.utils.ErrorResponseFactory
import com.example.solariotmobile.utils.UiText
import com.example.solariotmobile.utils.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

sealed interface LastTemperaturesUiState {
    data object Loading : LastTemperaturesUiState
    data class Success(val temperatures: List<TemperatureDto>) : LastTemperaturesUiState
    data class Error(val message: UiText, val sessionExpired: Boolean = false) : LastTemperaturesUiState
}

data class EvolutionUiState(
    val isLoading: Boolean = false,
    val error: UiText? = null,
    val temperatures: List<TemperatureDto> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class LastTemperaturesViewModel @Inject constructor(
    private val temperaturesRepository: TemperaturesRepository,
    private val stream: TemperatureStream
) : ViewModel() {

    private sealed interface StreamUpdate {
        /** A (manual) reconnection started. */
        data object Connecting : StreamUpdate
        data class Readings(val temperatures: List<TemperatureDto>) : StreamUpdate
        /** The stream stopped for good (session expired or unexpected error). */
        data class Failed(val cause: Throwable) : StreamUpdate
    }

    private data class Query(val aggregation: AggregationType, val start: LocalDateTime, val end: LocalDateTime)

    /** Bumped by [retry] to open a new connection after a fatal failure. */
    private val restartTrigger = MutableStateFlow(0)

    /**
     * The only connection of the screen, shared by the "last temperatures" and the chart.
     * It closes 5 s after the screen stops collecting (background) and stays open on rotation.
     *
     * Its only subscribers are the two `stateIn` below, which already wait [STOP_TIMEOUT_MS]: it stops
     * as soon as they do, otherwise the two timeouts would add up. The replay cache survives the stop.
     */
    private val updates: SharedFlow<StreamUpdate> = restartTrigger
        .flatMapLatest { restart ->
            stream.temperatureUpdates()
                .map<List<TemperatureDto>, StreamUpdate> { readings ->
                    StreamUpdate.Readings(readings.sortedBy { it.readingDeviceName })
                }
                .onStart { if (restart > 0) emit(StreamUpdate.Connecting) }
                // Must be caught before shareIn, otherwise the error would cancel viewModelScope.
                .catch { emit(StreamUpdate.Failed(it)) }
        }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)

    /** Updated directly from each event payload: no API call. */
    val lastTemperatures: StateFlow<LastTemperaturesUiState> = updates
        .runningFold<StreamUpdate, LastTemperaturesUiState>(LastTemperaturesUiState.Loading) { previous, update ->
            when (update) {
                // Keep showing the last known values while reconnecting.
                StreamUpdate.Connecting ->
                    previous as? LastTemperaturesUiState.Success ?: LastTemperaturesUiState.Loading
                is StreamUpdate.Readings -> LastTemperaturesUiState.Success(update.temperatures)
                is StreamUpdate.Failed -> update.cause.toErrorState()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LastTemperaturesUiState.Loading)

    private val _evolution = MutableStateFlow(EvolutionUiState())

    /**
     * Evolution chart. While collected, it also refreshes the chart once the stream has been quiet
     * for [EVOLUTION_REFRESH_DEBOUNCE], so the readings of the 3 devices give a single API call.
     */
    val evolution: StateFlow<EvolutionUiState> = channelFlow {
        launch {
            updates
                .filterIsInstance<StreamUpdate.Readings>()
                .debounce(EVOLUTION_REFRESH_DEBOUNCE)
                .collect { refreshEvolutionAfter(it.temperatures) }
        }
        _evolution.collect { send(it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), _evolution.value)

    private var query: Query? = null
    private var evolutionJob: Job? = null
    private var evolutionRequestId = 0L
    /** Newest reading already covered by the chart: older or equal events do not refresh it. */
    private var lastChartedReadingDate: LocalDateTime? = null

    /** Opens a new connection, after the stream stopped on an error. */
    fun retry() {
        restartTrigger.update { it + 1 }
    }

    /** Called by the chart when the user selects a period. */
    fun fetchTemperatures(aggregationType: AggregationType, startDate: LocalDateTime, endDate: LocalDateTime) {
        val selected = Query(aggregationType, startDate, endDate)
        query = selected
        // The fetch below already includes every reading known so far.
        lastChartedReadingDate = latestKnownReadings()?.newestDate()
        refreshEvolution(selected, background = false)
    }

    private fun refreshEvolutionAfter(readings: List<TemperatureDto>) {
        val selected = query ?: return
        val newest = readings.newestDate() ?: return
        val alreadyCharted = lastChartedReadingDate?.let { !newest.isAfter(it) } ?: false
        val inSelectedPeriod = !newest.isBefore(selected.start) && newest.isBefore(selected.end)
        if (alreadyCharted || !inSelectedPeriod) return

        lastChartedReadingDate = newest
        refreshEvolution(selected, background = true)
    }

    /**
     * @param background `true` for automatic refreshes: no spinner, and a failure keeps the current chart.
     */
    private fun refreshEvolution(selected: Query, background: Boolean) {
        evolutionJob?.cancel()
        val requestId = ++evolutionRequestId
        evolutionJob = viewModelScope.launch {
            if (!background) _evolution.update { it.copy(isLoading = true, error = null) }
            try {
                val response = temperaturesRepository.getTemperatures(selected.aggregation, selected.start, selected.end)
                if (response.isSuccessful) {
                    _evolution.update { it.copy(temperatures = response.body().orEmpty(), error = null) }
                } else {
                    val error = ErrorResponseFactory.createErrorMessage(response.code(), response.errorBody())
                    if (background) Log.w(TAG, "Background chart refresh failed: HTTP ${response.code()}")
                    else _evolution.update { it.copy(error = error) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = e.toUiText()
                if (!background) _evolution.update { it.copy(error = error) }
            } finally {
                // A cancelled (superseded) request must not hide the loading of the newer one.
                if (requestId == evolutionRequestId) _evolution.update { it.copy(isLoading = false) }
            }
        }
    }

    private fun latestKnownReadings(): List<TemperatureDto>? =
        (updates.replayCache.lastOrNull() as? StreamUpdate.Readings)?.temperatures

    private fun List<TemperatureDto>.newestDate(): LocalDateTime? = maxOfOrNull { it.collectionDate }

    private fun Throwable.toErrorState(): LastTemperaturesUiState.Error =
        if (this is Unauthorized) {
            LastTemperaturesUiState.Error(UiText.Resource(R.string.error_session_expired), sessionExpired = true)
        } else {
            LastTemperaturesUiState.Error(toUiText())
        }

    private companion object {
        const val TAG = "LastTemperaturesVM"
        const val STOP_TIMEOUT_MS = 5_000L
        val EVOLUTION_REFRESH_DEBOUNCE = 3.seconds
    }
}
