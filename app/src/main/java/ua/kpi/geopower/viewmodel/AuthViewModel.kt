package ua.kpi.geopower.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.geopower.data.local.UserSession
import ua.kpi.geopower.data.remote.RetrofitClient
import ua.kpi.geopower.data.repository.GeothermalRepository

data class AuthUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val errorLogs: List<String> = emptyList(),
    val simulateOffline: Boolean = false,
    val simulateServer503: Boolean = false
)

class AuthViewModel(
    private val repository: GeothermalRepository
) : ViewModel() {

    val session: StateFlow<UserSession> = repository.sessionFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UserSession()
    )

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        refreshErrorLogs()
    }

    fun authenticate(username: String, password: String, shift: String, isRegistration: Boolean) {
        val cleanUser = username.trim()
        if (cleanUser.length < 3) {
            _uiState.update { it.copy(errorMessage = "Логін має містити щонайменше 3 символи") }
            return
        }
        if (password.length < 6) {
            _uiState.update { it.copy(errorMessage = "Пароль має містити щонайменше 6 символів") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            val result = if (isRegistration) {
                repository.register(cleanUser, password, shift)
            } else {
                repository.login(cleanUser, password, shift)
            }
            result.fold(
                onSuccess = { userSession ->
                    repository.syncWells()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = "Ви увійшли як ${userSession.username} (${userSession.role})"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Помилка автентифікації"
                        )
                    }
                    refreshErrorLogs()
                }
            )
        }
    }

    fun toggleRole(currentRole: String) {
        viewModelScope.launch {
            val nextRole = if (currentRole.equals("ADMIN", ignoreCase = true)) "OPERATOR" else "ADMIN"
            repository.switchRole(nextRole).fold(
                onSuccess = { role ->
                    _uiState.update {
                        it.copy(
                            errorMessage = null,
                            statusMessage = "Демонстраційну роль змінено на $role"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                    refreshErrorLogs()
                }
            )
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
        }
    }

    fun setSimulateOffline(enabled: Boolean) {
        RetrofitClient.simulateNetworkFailure = enabled
        _uiState.update { it.copy(simulateOffline = enabled) }
    }

    fun setSimulateServer503(enabled: Boolean) {
        RetrofitClient.simulateServer503 = enabled
        _uiState.update { it.copy(simulateServer503 = enabled) }
    }

    fun refreshErrorLogs() {
        _uiState.update { it.copy(errorLogs = repository.readErrorLogs()) }
    }

    fun clearErrorLogs() {
        repository.clearErrorLogs()
        refreshErrorLogs()
        _uiState.update { it.copy(statusMessage = "Журнал помилок очищено") }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }
}