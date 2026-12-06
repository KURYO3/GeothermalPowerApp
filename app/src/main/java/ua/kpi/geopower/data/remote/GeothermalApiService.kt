package ua.kpi.geopower.data.remote

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

data class AuthRequestDto(
    val username: String,
    val password: String,
    val shift: String = "Зміна №1"
)

data class AuthResponseDto(
    val token: String,
    val username: String,
    val role: String
)

data class RoleSwitchRequestDto(
    val role: String
)

data class WellDto(
    val id: Int,
    val name: String,
    val stationType: String,
    val location: String,
    val temperatureC: Double,
    val pressureBar: Double,
    val flowRateKgS: Double,
    val currentPowerKw: Double,
    val maxPowerKw: Double,
    val serviceStatus: String,
    val updatedAtMs: Long = GeothermalMockApiInterceptor.SEED_TIMESTAMP_MS
)

data class ForecastDto(
    val dayLabel: String,
    val predictedPowerKw: Double,
    val expectedTempC: Double,
    val expectedPressureBar: Double
)

interface GeothermalApiService {

    @POST("api/auth/login")
    suspend fun login(@Body request: AuthRequestDto): AuthResponseDto

    @POST("api/auth/register")
    suspend fun register(@Body request: AuthRequestDto): AuthResponseDto

    @POST("api/auth/demo-role")
    suspend fun switchDemoRole(@Body request: RoleSwitchRequestDto): AuthResponseDto

    @POST("api/auth/logout")
    suspend fun logout()

    @GET("api/wells")
    suspend fun getWells(): List<WellDto>

    @POST("api/wells")
    suspend fun createWell(@Body well: WellDto): WellDto

    @PUT("api/wells/{id}")
    suspend fun updateWell(@Path("id") wellId: Int, @Body well: WellDto): WellDto

    @DELETE("api/wells/{id}")
    suspend fun deleteWell(@Path("id") wellId: Int)

    @GET("api/wells/{id}/forecasts")
    suspend fun getForecasts(@Path("id") wellId: Int): List<ForecastDto>
}