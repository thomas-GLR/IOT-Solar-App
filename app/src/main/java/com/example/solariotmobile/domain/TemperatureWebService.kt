package com.example.solariotmobile.domain

import com.example.solariotmobile.data.AggregationType
import com.example.solariotmobile.data.CreateResistanceStateDto
import com.example.solariotmobile.data.EspParameterDto
import com.example.solariotmobile.data.EspParameters
import com.example.solariotmobile.data.ReadingDeviceName
import com.example.solariotmobile.data.ResistanceStateDto
import com.example.solariotmobile.data.TemperatureDto
import com.example.solariotmobile.data.auth.ChangePasswordRequest
import com.example.solariotmobile.data.auth.TokenResponse
import com.example.solariotmobile.data.auth.UserMeDto
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query
import java.time.LocalDate
import java.time.LocalDateTime

interface TemperatureWebService {
    @GET("temperatures/last-temperatures")
    suspend fun getLastTemperatures(): Response<List<TemperatureDto>>

    @GET("temperatures")
    suspend fun getTemperatures(
        @Query("aggregation_type") aggregationType: AggregationType?,
        @Query("start_date") startDate: LocalDateTime?,
        @Query("end_date") endDate: LocalDateTime?
    ): Response<List<TemperatureDto>>

    @GET("temperatures/detail")
    suspend fun getDetailTemperatures(
        @Query("first_date")firstDate: LocalDateTime,
        @Query("end_date")endDate: LocalDateTime,
        @Query("reading_device_name")readingDeviceName: ReadingDeviceName
    ): Response<List<TemperatureDto>>

    @GET("/")
    fun getHelloWorld(): Call<String>

    @GET("resistance")
    suspend fun getLastResistanceState(): Response<ResistanceStateDto>

    @GET("resistance")
    suspend fun getResistancesStates(): Response<List<ResistanceStateDto>>

    @POST("resistance")
    suspend fun createResistanceState(@Body createResistanceStateDto: CreateResistanceStateDto): Response<ResistanceStateDto>

    @GET("parameter/esp")
    suspend fun getEspParameters(): Response<EspParameterDto>

    @PUT("parameter/esp")
    suspend fun saveEspParameters(@Body espParameterDto: EspParameterDto): Response<Unit>

    @GET("users/me")
    suspend fun getMe(): Response<UserMeDto>

    /** 200 returns new tokens: every other session is closed and the old tokens are dead. */
    @PUT("users/me/password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<TokenResponse>
}