package ua.kpi.geopower.data.remote

import com.google.gson.Gson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import ua.kpi.geopower.data.local.SessionPreferences
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.random.Random

// Додає Bearer-токен до захищених запитів. Вхід і реєстрація відкриті.
class AuthInterceptor(
    private val prefs: SessionPreferences
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        if (path.endsWith("/api/auth/login") || path.endsWith("/api/auth/register")) {
            return chain.proceed(original)
        }
        val token = runBlocking { prefs.sessionFlow.first().token }
        val updated = if (!token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        return chain.proceed(updated)
    }
}

// Створює і перевіряє демонстраційний токен власного формату з підписом SHA-256.
object MockTokenManager {
    private const val MOCK_SECRET = "GeoPower_KPI_2026_SCADA_Key"

    data class TokenClaims(val username: String, val role: String)

    fun issueToken(username: String, role: String): String {
        val normalizedRole = if (role.equals("ADMIN", ignoreCase = true)) "ADMIN" else "OPERATOR"
        val sig = sign(username, normalizedRole)
        return "gp_jwt.$normalizedRole.$username.$sig"
    }

    fun verifyToken(token: String?): TokenClaims? {
        if (token.isNullOrBlank()) return null
        val parts = token.split(".")
        if (parts.size != 4 || parts[0] != "gp_jwt") return null
        val role = parts[1]
        val username = parts[2]
        val providedSig = parts[3]
        if (role != "ADMIN" && role != "OPERATOR") return null
        if (username.length < 3) return null
        val expectedSig = sign(username, role)
        return if (providedSig == expectedSig) TokenClaims(username, role) else null
    }

    private fun sign(username: String, role: String): String {
        val raw = "$role:$username:$MOCK_SECRET"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}

// OkHttp обробляє демонстраційні REST-запити в пам'яті й перевіряє токен та роль.
class GeothermalMockApiInterceptor : Interceptor {

    companion object {
        const val SEED_TIMESTAMP_MS = 1_700_000_000_000L
    }

    private data class StoredAccount(
        val username: String,
        val password: String,
        var role: String
    )

    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val lock = Any()

    private val accounts = mutableMapOf(
        "admin_geotes" to StoredAccount("admin_geotes", "GeoPower2026", "ADMIN"),
        "operator_1" to StoredAccount("operator_1", "Operator2026", "OPERATOR")
    )
    private val revokedTokens = mutableSetOf<String>()

    private val remoteWells = mutableListOf(
        WellDto(
            id = 1,
            name = "Берегівська ГЕОТЕС-1",
            stationType = "Геотермальна",
            location = "48.206000, 22.644000",
            temperatureC = 192.0,
            pressureBar = 18.4,
            flowRateKgS = 26.0,
            currentPowerKw = 1990.0,
            maxPowerKw = 2500.0,
            serviceStatus = "Активна",
            updatedAtMs = SEED_TIMESTAMP_MS
        ),
        WellDto(
            id = 2,
            name = "Мукачівська Бінарна-2",
            stationType = "Бінарна ГЕОТЕС",
            location = "48.441000, 22.718000",
            temperatureC = 218.5,
            pressureBar = 26.2,
            flowRateKgS = 28.5,
            currentPowerKw = 2658.0,
            maxPowerKw = 3100.0,
            serviceStatus = "Активна",
            updatedAtMs = SEED_TIMESTAMP_MS
        ),
        WellDto(
            id = 3,
            name = "Ужгородська Св-3",
            stationType = "Парогідротермальна",
            location = "48.620800, 22.287900",
            temperatureC = 241.0,
            pressureBar = 31.4,
            flowRateKgS = 31.0,
            currentPowerKw = 3328.0,
            maxPowerKw = 3500.0,
            serviceStatus = "Активна",
            updatedAtMs = SEED_TIMESTAMP_MS
        ),
        WellDto(
            id = 4,
            name = "Косівська Бінарна-4",
            stationType = "Бінарна ГЕОТЕС",
            location = "48.310600, 25.095400",
            temperatureC = 168.0,
            pressureBar = 14.8,
            flowRateKgS = 19.0,
            currentPowerKw = 1169.0,
            maxPowerKw = 2000.0,
            serviceStatus = "На ремонті",
            updatedAtMs = SEED_TIMESTAMP_MS
        ),
        WellDto(
            id = 5,
            name = "КПІ Дослідна ГЕОТЕС-5",
            stationType = "Геотермальна",
            location = "50.449820, 30.459630",
            temperatureC = 184.0,
            pressureBar = 17.5,
            flowRateKgS = 22.0,
            currentPowerKw = 1575.0,
            maxPowerKw = 2200.0,
            serviceStatus = "Активна",
            updatedAtMs = SEED_TIMESTAMP_MS
        )
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath

        if (RetrofitClient.simulateNetworkFailure) {
            throw IOException("Імітація втрати зв'язку з демонстраційним API")
        }

        if (RetrofitClient.simulateServer503 && !path.contains("/auth/")) {
            return jsonResponse(request, 503, "Service Unavailable", """{"error":"SCADA overloaded"}""")
        }

        synchronized(lock) {
            // Відкриті маршрути входу й реєстрації
            if (path.endsWith("/api/auth/login") && request.method == "POST") {
                val reqDto = parseBody<AuthRequestDto>(request)
                    ?: return jsonResponse(request, 400, "Bad Request", """{"error":"Invalid login payload"}""")
                val username = reqDto.username.trim()
                val stored = accounts[username]
                if (stored == null || stored.password != reqDto.password) {
                    return jsonResponse(request, 401, "Unauthorized", """{"error":"Невірний логін або пароль"}""")
                }
                val token = MockTokenManager.issueToken(stored.username, stored.role)
                revokedTokens.remove(token)
                return jsonResponse(request, 200, "OK", gson.toJson(AuthResponseDto(token, stored.username, stored.role)))
            }

            if (path.endsWith("/api/auth/register") && request.method == "POST") {
                val reqDto = parseBody<AuthRequestDto>(request)
                    ?: return jsonResponse(request, 400, "Bad Request", """{"error":"Invalid register payload"}""")
                val username = reqDto.username.trim()
                if (username.length < 3 || reqDto.password.length < 6) {
                    return jsonResponse(request, 400, "Bad Request", """{"error":"Мінімум 3 символи логіна та 6 пароля"}""")
                }
                if (accounts.containsKey(username)) {
                    return jsonResponse(request, 409, "Conflict", """{"error":"Логін вже зайнятий"}""")
                }
                val role = if (username.contains("admin", ignoreCase = true)) "ADMIN" else "OPERATOR"
                accounts[username] = StoredAccount(username, reqDto.password, role)
                val token = MockTokenManager.issueToken(username, role)
                revokedTokens.remove(token)
                return jsonResponse(request, 200, "OK", gson.toJson(AuthResponseDto(token, username, role)))
            }

            // Для захищених маршрутів перевіряємо демонстраційний токен.
            val authHeader = request.header("Authorization")
            val rawToken = authHeader?.removePrefix("Bearer ")?.trim()
            if (rawToken.isNullOrBlank() || rawToken in revokedTokens) {
                return jsonResponse(request, 401, "Unauthorized", """{"error":"Відсутній або відкликаний токен"}""")
            }
            val claims = MockTokenManager.verifyToken(rawToken)
                ?: return jsonResponse(request, 401, "Unauthorized", """{"error":"Недійсний токен доступу"}""")

            // Керування сесією після автентифікації
            if (path.endsWith("/api/auth/logout") && request.method == "POST") {
                revokedTokens.add(rawToken)
                return jsonResponse(request, 200, "OK", """{"status":"logged_out"}""")
            }

            if (path.endsWith("/api/auth/demo-role") && request.method == "POST") {
                val reqDto = parseBody<RoleSwitchRequestDto>(request)
                    ?: return jsonResponse(request, 400, "Bad Request", """{"error":"Missing role"}""")
                val nextRole = if (reqDto.role.equals("ADMIN", ignoreCase = true)) "ADMIN" else "OPERATOR"
                accounts[claims.username]?.role = nextRole
                val newToken = MockTokenManager.issueToken(claims.username, nextRole)
                revokedTokens.remove(newToken)
                return jsonResponse(request, 200, "OK", gson.toJson(AuthResponseDto(newToken, claims.username, nextRole)))
            }

            // Читання потребує активної сесії, а зміни дозволені адміністратору.
            if (path.endsWith("/api/wells") && request.method == "GET") {
                return jsonResponse(request, 200, "OK", gson.toJson(remoteWells.toList()))
            }

            if (path.endsWith("/api/wells") && request.method == "POST") {
                if (claims.role != "ADMIN") {
                    return jsonResponse(request, 403, "Forbidden", """{"error":"Створення доступне лише ADMIN"}""")
                }
                val incoming = parseBody<WellDto>(request)
                    ?: return jsonResponse(request, 400, "Bad Request", """{"error":"Invalid well payload"}""")
                val assignedId = if (incoming.id > 0) incoming.id else (remoteWells.maxOfOrNull { it.id } ?: 0) + 1
                val saved = incoming.copy(id = assignedId)
                remoteWells.removeAll { it.id == assignedId }
                remoteWells.add(saved)
                return jsonResponse(request, 200, "OK", gson.toJson(saved))
            }

            val wellIdMatch = Regex("""/api/wells/(\d+)$""").find(path)
            if (wellIdMatch != null) {
                val targetId = wellIdMatch.groupValues[1].toInt()
                if (request.method == "PUT") {
                    if (claims.role != "ADMIN") {
                        return jsonResponse(request, 403, "Forbidden", """{"error":"Редагування доступне лише ADMIN"}""")
                    }
                    val incoming = parseBody<WellDto>(request)
                        ?: return jsonResponse(request, 400, "Bad Request", """{"error":"Invalid well payload"}""")
                    val saved = incoming.copy(id = targetId)
                    remoteWells.removeAll { it.id == targetId }
                    remoteWells.add(saved)
                    return jsonResponse(request, 200, "OK", gson.toJson(saved))
                }
                if (request.method == "DELETE") {
                    if (claims.role != "ADMIN") {
                        return jsonResponse(request, 403, "Forbidden", """{"error":"Видалення доступне лише ADMIN"}""")
                    }
                    remoteWells.removeAll { it.id == targetId }
                    return jsonResponse(request, 200, "OK", """{"deleted":$targetId}""")
                }
            }

            if (path.contains("/forecasts") && request.method == "GET") {
                val rnd = Random(path.hashCode())
                val forecasts = (1..7).map { day ->
                    val temp = 175.0 + rnd.nextDouble() * 55.0
                    val pressure = 15.0 + rnd.nextDouble() * 14.0
                    val power = 1400.0 + rnd.nextDouble() * 1400.0
                    ForecastDto(
                        dayLabel = "День +$day",
                        predictedPowerKw = (power * 10).toInt() / 10.0,
                        expectedTempC = (temp * 10).toInt() / 10.0,
                        expectedPressureBar = (pressure * 10).toInt() / 10.0
                    )
                }
                return jsonResponse(request, 200, "OK", gson.toJson(forecasts))
            }

            return jsonResponse(request, 404, "Not Found", """{"error":"Route not found"}""")
        }
    }

    private inline fun <reified T> parseBody(request: Request): T? {
        return try {
            val buffer = okio.Buffer()
            request.body?.writeTo(buffer)
            gson.fromJson(buffer.readUtf8(), T::class.java)
        } catch (_: Exception) {
            null
        }
    }

    private fun jsonResponse(request: Request, code: Int, message: String, body: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(message)
            .body(body.toResponseBody(jsonMediaType))
            .build()
    }
}

object RetrofitClient {
    private const val BASE_URL = "https://scada.geopower.kpi.ua/"

    @Volatile
    var simulateNetworkFailure: Boolean = false

    @Volatile
    var simulateServer503: Boolean = false

    fun createApiService(prefs: SessionPreferences): GeothermalApiService {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor(prefs))
            .addInterceptor(GeothermalMockApiInterceptor())
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GeothermalApiService::class.java)
    }
}