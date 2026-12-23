package com.example.solariotmobile.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.solariotmobile.BuildConfig
import com.example.solariotmobile.R
import com.example.solariotmobile.domain.auth.SessionManager
import com.example.solariotmobile.domain.ApiServiceProvider
import com.example.solariotmobile.domain.TemperatureWebService
import com.example.solariotmobile.repository.SettingRepository
import com.example.solariotmobile.utils.NetworkUtils
import com.example.solariotmobile.utils.UiText
import com.example.solariotmobile.utils.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.converter.scalars.ScalarsConverterFactory
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingRepository: SettingRepository,
    private val apiServiceProvider: ApiServiceProvider,
    private val sessionManager: SessionManager
) : ViewModel() {

    /** `http://` is only for the local development API: release builds accept HTTPS only. */
    val isCleartextAllowed: Boolean = BuildConfig.DEBUG

    private val _loading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> get() = _loading

    private val _failure = MutableLiveData(false)
    val isFailure: LiveData<Boolean> get() = _failure

    private val _message = MutableLiveData<UiText?>(null)
    val getMessage: LiveData<UiText?> get() = _message

    private val _serverAddress = MutableStateFlow("")
    val serverAddress: StateFlow<String> = _serverAddress

    private val _serverPort = MutableStateFlow("")
    val serverPort: StateFlow<String> = _serverPort

    private val _isSecureProtocol = MutableStateFlow(false)
    val isSecureProtocol: StateFlow<Boolean> = _isSecureProtocol

    init {
        loadSettings()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            _serverAddress.value = settingRepository.getServerAddress.first()
            _serverPort.value = settingRepository.getServerPort.first()
            _isSecureProtocol.value =
                !isCleartextAllowed || isSecureProtocol(settingRepository.getNetworkProtocol.first())
        }
    }

    fun testConnection(address: String, port: String, isHttpsEnabled: Boolean) {
        _loading.value = true
        _failure.value = false
        _message.value = null

        val networkProtocol = getNetworkProtocol(isHttpsEnabled)
        if (!NetworkUtils.isProtocolAllowed(networkProtocol, isCleartextAllowed)) {
            _loading.value = false
            _failure.value = true
            _message.value = UiText.Resource(R.string.settings_https_required)
            return
        }

        viewModelScope.launch {
            try {
                val retrofit = Retrofit.Builder()
                    .baseUrl(NetworkUtils.buildBaseUrl(networkProtocol, address, port))
                    .addConverterFactory(ScalarsConverterFactory.create())
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                val temperaturesWebService: TemperatureWebService =
                    retrofit.create(TemperatureWebService::class.java)

                val callGetHelloWorld = temperaturesWebService.getHelloWorld()
                callGetHelloWorld.enqueue(object : Callback<String> {
                    override fun onResponse(
                        call: Call<String>,
                        response: Response<String>
                    ) {
                        _loading.value = false

                        // TODO save settings if connexion is successful
                        if (response.isSuccessful) {
                            _failure.value = false
                            _message.value = UiText.Resource(R.string.settings_connection_success)
                        } else {
                            _failure.value = true
                            _message.value = response.message().takeIf { it.isNotBlank() }
                                ?.let { UiText.Resource(R.string.settings_server_not_responding, it) }
                                ?: UiText.Resource(R.string.settings_server_not_responding_no_message)
                        }
                    }

                    override fun onFailure(call: Call<String>, throwable: Throwable) {
                        _failure.value = true
                        _loading.value = false
                        _message.value = throwable.toUiText()
                    }
                })

            } catch (exception: Exception) {
                _failure.value = true
                _loading.value = false
                _message.value = exception.toUiText()
            }
        }
    }

//    val serverAddressState: StateFlow<String> =
//        settingRepository.getServerAddress.map { serverName -> serverName }
//            .stateIn(
//                scope = viewModelScope,
//                started = SharingStarted.WhileSubscribed(5000),
//                initialValue = ""
//            )
//
//    val serverPortState: StateFlow<String> =
//        settingRepository.getServerPort.map { serverName -> serverName }
//            .stateIn(
//                scope = viewModelScope,
//                started = SharingStarted.WhileSubscribed(5000),
//                initialValue = ""
//            )
//
//    val networkProtocolState: StateFlow<Boolean> =
//        settingRepository.getNetworkProtocol.map { networkProtocol -> networkProtocol == "https" }
//            .stateIn(
//                scope = viewModelScope,
//                started = SharingStarted.WhileSubscribed(5000),
//                initialValue = false
//            )

    fun saveServerSettings(serverAddress: String, serverPort: String, isHttpsEnabled: Boolean) {
        val networkProtocol = getNetworkProtocol(isHttpsEnabled)
        if (!NetworkUtils.isProtocolAllowed(networkProtocol, isCleartextAllowed)) {
            _failure.value = true
            _message.value = UiText.Resource(R.string.settings_https_required)
            return
        }
        viewModelScope.launch {
            // The tokens belong to the previous server: end that session (on the old server) first.
            sessionManager.logout()
            settingRepository.saveServerSettings(serverAddress, serverPort, networkProtocol)

            apiServiceProvider.triggerServiceReload()
        }
    }

    private fun getNetworkProtocol(isHttpsEnabled: Boolean): String {
        return if (isHttpsEnabled) NetworkUtils.DEFAULT_PROTOCOL else NetworkUtils.CLEARTEXT_PROTOCOL
    }

    private fun isSecureProtocol(networkProtocol: String): Boolean {
        return networkProtocol == NetworkUtils.DEFAULT_PROTOCOL
    }
}