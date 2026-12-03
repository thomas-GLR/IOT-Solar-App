package com.example.solariotmobile.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.solariotmobile.data.ReadingDeviceName
import com.example.solariotmobile.data.TemperatureDto
import com.example.solariotmobile.repository.TemperaturesRepository
import com.example.solariotmobile.R
import com.example.solariotmobile.utils.UiText
import com.example.solariotmobile.utils.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class GridDetailViewModel @Inject constructor(private val temperaturesRepository: TemperaturesRepository) :
    ViewModel() {

    // Detail screen
    private val _selectedDate = MutableStateFlow(LocalDate.now())
    private val _selectedReadingDeviceName = MutableStateFlow(ReadingDeviceName.TOP)

    private val _loadingDetail = MutableStateFlow(true)
    val isLoadingDetail: StateFlow<Boolean> get() = _loadingDetail.asStateFlow()
    private val _failureDetail = MutableStateFlow(false)
    val isFailureDetail: StateFlow<Boolean> get() = _failureDetail.asStateFlow()
    private val _messageDetail = MutableStateFlow<UiText?>(null)
    val getMessageDetail: StateFlow<UiText?> = _messageDetail.asStateFlow()
    private val _temperaturesDetail = MutableStateFlow(emptyList<TemperatureDto>())
    val temperaturesDetail: StateFlow<List<TemperatureDto>> get() = _temperaturesDetail.asStateFlow()

    fun fetchDetailTemperatures(date: LocalDate, readingDeviceName: ReadingDeviceName) {
        updateTemperatureDetailSearchParam(date, readingDeviceName)
        _loadingDetail.value = true
        _failureDetail.value = false
        _messageDetail.value = null
        _temperaturesDetail.value = mutableListOf()

        viewModelScope.launch {
            try {
                val response = temperaturesRepository.getDetailTemperatures(
                    date.atStartOfDay(),
                    date.plusDays(1).atStartOfDay(),
                    readingDeviceName
                )

                _loadingDetail.value = false

                if (response.isSuccessful) {
                    _temperaturesDetail.value =
                        if (response.body() == null) emptyList() else response.body()!!
                } else {
                    _failureDetail.value = true
                    _messageDetail.value = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
                        ?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.error_fetch_temperatures)
                }
            } catch (exception: Exception) {
                _loadingDetail.value = false
                _failureDetail.value = true
                _messageDetail.value = exception.toUiText()
            }
        }
    }

    private fun updateTemperatureDetailSearchParam(selectedDate: LocalDate, selectedReadingDevice: ReadingDeviceName) {
        _selectedDate.value = selectedDate
        _selectedReadingDeviceName.value = selectedReadingDevice
    }
}