package ua.kpi.practical_example_1.pw6.lab23.model

// Категорія файла енергетичного об'єкта.
enum class MediaType(val label: String) {
    PHOTO("Фото"),
    DOCUMENT("Документ")
}

// Збережене фото або документ, прив'язаний до енергетичного об'єкта.
data class GeothermalMediaItem(
    val id: String,
    val displayName: String,
    val fileName: String,
    val filePath: String,
    val type: MediaType,
    val mimeType: String,
    val objectName: String,
    val sizeKb: Long,
    val addedAtMs: Long
)