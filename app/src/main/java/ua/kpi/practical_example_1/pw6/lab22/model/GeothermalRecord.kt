package ua.kpi.practical_example_1.pw6.lab22.model

// Запис вимірювань для збереження в CSV та JSON.
data class GeothermalRecord(
    val date: String,                 // Дата у форматі yyyy-MM-dd
    val wellName: String,             // Назва свердловини / енергоблоку
    val powerKw: Double,              // Вироблена потужність (кВт)
    val temperatureC: Double,         // Температура теплоносія (°C)
    val status: String = "Активна"    // "Активна", "Обслуговування", "Помилка"
)