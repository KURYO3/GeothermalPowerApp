package ua.kpi.geopower.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import retrofit2.HttpException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

interface ErrorLogger {
    fun handleException(throwable: Throwable): String
    fun logError(message: String)
    fun readLogs(): List<String>
    fun clearLogs()
}

class AndroidErrorLogger(private val context: Context) : ErrorLogger {
    override fun handleException(throwable: Throwable): String =
        ErrorHandler.handleException(context, throwable)

    override fun logError(message: String) = ErrorHandler.logError(context, message)
    override fun readLogs(): List<String> = ErrorHandler.readLogs(context)
    override fun clearLogs() = ErrorHandler.clearLogs(context)
}

object ErrorHandler {

    private const val TAG = "GeoPowerErrorHandler"
    private const val LOG_FILE_NAME = "error_log.txt"

    fun isInternetAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun logError(context: Context, message: String) {
        try {
            val file = File(context.filesDir, LOG_FILE_NAME)
            val time = SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()).format(Date())
            FileOutputStream(file, true).bufferedWriter().use { writer ->
                writer.write("[$time] $message\n")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Не вдалося записати помилку в журнал: ${e.localizedMessage}")
        }
    }

    fun readLogs(context: Context): List<String> {
        return try {
            val file = File(context.filesDir, LOG_FILE_NAME)
            if (file.exists()) file.readLines().reversed().take(40) else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearLogs(context: Context) {
        try {
            val file = File(context.filesDir, LOG_FILE_NAME)
            if (file.exists()) file.writeText("")
        } catch (_: Exception) {
        }
    }

    fun formatThrowable(throwable: Throwable): String = when (throwable) {
        is HttpException -> when (throwable.code()) {
            400 -> "HTTP 400: Некоректні параметри запиту"
            401 -> "HTTP 401: Неправильні облікові дані або недійсний токен доступу"
            403 -> "HTTP 403: Дію може виконати лише адміністратор"
            404 -> "HTTP 404: Дані свердловини не знайдено"
            409 -> "HTTP 409: Цей логін уже зареєстровано"
            503 -> "HTTP 503: Демонстраційний API тимчасово недоступний"
            else -> "HTTP ${throwable.code()}: Помилка віддаленого сервера"
        }
        is IOException -> "Мережевий збій: ${throwable.localizedMessage ?: "відсутній зв'язок із сервером"}"
        else -> "Помилка: ${throwable.localizedMessage ?: "невідомий виняток"}"
    }

    fun handleException(context: Context, throwable: Throwable): String {
        val message = formatThrowable(throwable)
        Log.e(TAG, message, throwable)
        logError(context, message)
        return message
    }
}