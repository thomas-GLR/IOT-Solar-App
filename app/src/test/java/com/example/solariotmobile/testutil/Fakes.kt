package com.example.solariotmobile.testutil

import com.example.solariotmobile.data.AggregationType
import com.example.solariotmobile.data.CreateResistanceStateDto
import com.example.solariotmobile.data.EspParameterDto
import com.example.solariotmobile.data.LoginDto
import com.example.solariotmobile.data.ReadingDeviceName
import com.example.solariotmobile.data.ResistanceStateDto
import com.example.solariotmobile.data.TemperatureDto
import com.example.solariotmobile.domain.ApiServiceProvider
import com.example.solariotmobile.domain.AuthService
import com.example.solariotmobile.domain.TemperatureWebService
import com.example.solariotmobile.domain.TokenResponse
import com.example.solariotmobile.repository.TemperatureStream
import com.example.solariotmobile.repository.TemperaturesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import retrofit2.Call
import retrofit2.Response
import java.time.LocalDateTime
import javax.inject.Provider

fun temperature(device: ReadingDeviceName, date: LocalDateTime, value: Double = 20.0, id: Int = 1) =
    TemperatureDto(id = id, temperature = value, collectionDate = date, readingDeviceName = device)

/** Stream driven by the test. Each collection is one "connection". */
class FakeTemperatureStream : TemperatureStream {
    private val events = MutableSharedFlow<Result<List<TemperatureDto>>>()

    var connections = 0
        private set
    var activeConnections = 0
        private set

    suspend fun send(readings: List<TemperatureDto>) = events.emit(Result.success(readings))
    suspend fun fail(cause: Throwable) = events.emit(Result.failure(cause))

    override fun temperatureUpdates(): Flow<List<TemperatureDto>> = flow {
        connections++
        activeConnections++
        try {
            events.collect { emit(it.getOrThrow()) }
        } finally {
            activeConnections--
        }
    }
}

data class TemperaturesCall(val aggregation: AggregationType?, val start: LocalDateTime?, val end: LocalDateTime?)

class FakeTemperatureWebService : TemperatureWebService {
    val temperaturesCalls = mutableListOf<TemperaturesCall>()
    var lastTemperaturesCalls = 0
        private set

    /** Answer of getTemperatures; may suspend to simulate a slow request. */
    var temperaturesAnswer: suspend (TemperaturesCall) -> Response<List<TemperatureDto>> =
        { Response.success(emptyList()) }

    override suspend fun getLastTemperatures(): Response<List<TemperatureDto>> {
        lastTemperaturesCalls++
        return Response.success(emptyList())
    }

    override suspend fun getTemperatures(
        aggregationType: AggregationType?,
        startDate: LocalDateTime?,
        endDate: LocalDateTime?
    ): Response<List<TemperatureDto>> {
        val call = TemperaturesCall(aggregationType, startDate, endDate)
        temperaturesCalls += call
        return temperaturesAnswer(call)
    }

    override suspend fun getDetailTemperatures(
        firstDate: LocalDateTime,
        endDate: LocalDateTime,
        readingDeviceName: ReadingDeviceName
    ): Response<List<TemperatureDto>> = TODO("Not used")

    override fun getHelloWorld(): Call<String> = TODO("Not used")
    override suspend fun getLastResistanceState(): Response<ResistanceStateDto> = TODO("Not used")
    override suspend fun getResistancesStates(): Response<List<ResistanceStateDto>> = TODO("Not used")
    override suspend fun createResistanceState(createResistanceStateDto: CreateResistanceStateDto): Response<ResistanceStateDto> = TODO("Not used")
    override suspend fun getEspParameters(): Response<EspParameterDto> = TODO("Not used")
    override suspend fun saveEspParameters(espParameterDto: EspParameterDto): Response<Unit> = TODO("Not used")
    override suspend fun refreshToken(refreshToken: String): Response<TokenResponse> = TODO("Not used")
    override suspend fun login(loginDto: LoginDto): Response<TokenResponse> = TODO("Not used")
    override fun loginWithCall(loginDto: LoginDto): Call<TokenResponse> = TODO("Not used")
}

fun FakeTemperatureWebService.asRepository() = TemperaturesRepository(
    ApiServiceProvider(
        Provider<AuthService> { error("AuthService not used") },
        Provider<TemperatureWebService> { this }
    )
)
