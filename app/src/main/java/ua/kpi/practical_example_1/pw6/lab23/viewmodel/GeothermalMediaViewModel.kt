package ua.kpi.practical_example_1.pw6.lab23.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import ua.kpi.practical_example_1.pw6.lab23.model.GeothermalMediaItem
import ua.kpi.practical_example_1.pw6.lab23.model.MediaType
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class MediaFilter(val label: String) {
    ALL("Всі"),
    PHOTO("Фото"),
    DOCUMENT("Документи")
}

enum class MediaSort(val label: String) {
    DATE("За датою"),
    TYPE("За типом"),
    NAME("За назвою")
}

data class MediaUiState(
    val selectedObject: String = GeothermalMediaViewModel.ALL_OBJECTS,
    val items: List<GeothermalMediaItem> = emptyList(),
    val filter: MediaFilter = MediaFilter.ALL,
    val sort: MediaSort = MediaSort.DATE,
    val isGridMode: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

// Імпортує фото й документи за URI та зберігає зв'язок з об'єктом у JSON-індексі.
class GeothermalMediaViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val ALL_OBJECTS = "Усі об'єкти"
        private const val BEREHOVE_WELL = "Берегівська ГЕОТЕС (Св-1)"
    }

    val energyObjects = listOf(
        BEREHOVE_WELL,
        "Мукачівський бінарний блок",
        "Турбінний цех №2"
    )

    val filterObjects = listOf(ALL_OBJECTS) + energyObjects

    private val mediaDir = File(application.filesDir, "geothermal_media").apply { mkdirs() }
    private val indexFile = File(mediaDir, "media_index.json")

    private val _uiState = MutableStateFlow(MediaUiState())
    val uiState: StateFlow<MediaUiState> = _uiState.asStateFlow()

    init {
        loadSavedItems()
    }

    fun selectObject(name: String) = _uiState.update { it.copy(selectedObject = name) }
    fun setFilter(filter: MediaFilter) = _uiState.update { it.copy(filter = filter) }
    fun setSort(sort: MediaSort) = _uiState.update { it.copy(sort = sort) }
    fun toggleGridMode(isGrid: Boolean) = _uiState.update { it.copy(isGridMode = isGrid) }

    fun getTargetObjectForNewFile(selected: String = _uiState.value.selectedObject): String {
        return if (selected == ALL_OBJECTS) energyObjects.first() else selected
    }

    // Фільтрує файли за об'єктом і типом, потім сортує результати.
    fun getVisibleItems(state: MediaUiState): List<GeothermalMediaItem> {
        val filtered = state.items.filter { item ->
            val matchesObject = state.selectedObject == ALL_OBJECTS ||
                    item.objectName == state.selectedObject
            val matchesType = when (state.filter) {
                MediaFilter.ALL -> true
                MediaFilter.PHOTO -> item.type == MediaType.PHOTO
                MediaFilter.DOCUMENT -> item.type == MediaType.DOCUMENT
            }
            matchesObject && matchesType
        }
        return when (state.sort) {
            MediaSort.DATE -> filtered.sortedByDescending { it.addedAtMs }
            MediaSort.TYPE -> filtered.sortedWith(
                compareBy<GeothermalMediaItem> { it.type.ordinal }.thenByDescending { it.addedAtMs }
            )
            MediaSort.NAME -> filtered.sortedBy { it.displayName.lowercase() }
        }
    }

    fun importPhoto(uri: Uri) {
        val ctx = getApplication<Application>()
        val targetObject = getTargetObjectForNewFile()

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val item = withContext(Dispatchers.IO) {
                    val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                    if (!mime.startsWith("image/")) {
                        throw IllegalArgumentException("Обраний файл не є зображенням ($mime)")
                    }
                    val originalName = queryDisplayName(uri) ?: "photo_${System.currentTimeMillis()}.jpg"
                    val baseName = originalName.substringBeforeLast(".")
                    val id = UUID.randomUUID().toString()
                    val destFile = File(mediaDir, "img_${id.take(8)}.jpg")

                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    ctx.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, boundsOpts)
                    }
                    val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 1280, 1280)
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }

                    val bitmap = ctx.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, decodeOpts)
                    } ?: throw IllegalStateException("Не вдалося декодувати зображення")

                    FileOutputStream(destFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    }
                    bitmap.recycle()

                    GeothermalMediaItem(
                        id = id,
                        displayName = "$baseName.jpg",
                        fileName = destFile.name,
                        filePath = destFile.absolutePath,
                        type = MediaType.PHOTO,
                        mimeType = "image/jpeg",
                        objectName = targetObject,
                        sizeKb = (destFile.length() / 1024L).coerceAtLeast(1L),
                        addedAtMs = System.currentTimeMillis()
                    )
                }
                addAndPersist(item, "Фото оптимізовано та збережено для «$targetObject» (${item.sizeKb} КБ)")
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Помилка імпорту фото: ${e.localizedMessage}") }
            }
        }
    }

    fun importDocument(uri: Uri) {
        val ctx = getApplication<Application>()
        val targetObject = getTargetObjectForNewFile()

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val item = withContext(Dispatchers.IO) {
                    val originalName = queryDisplayName(uri) ?: "doc_${System.currentTimeMillis()}.pdf"
                    val ext = originalName.substringAfterLast(".", "").lowercase()
                    val mime = ctx.contentResolver.getType(uri) ?: when (ext) {
                        "pdf" -> "application/pdf"
                        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        "txt" -> "text/plain"
                        else -> "application/octet-stream"
                    }

                    val allowed = mime == "application/pdf" ||
                            mime == "text/plain" ||
                            mime.contains("wordprocessingml") ||
                            ext in listOf("pdf", "docx", "txt")

                    if (!allowed) {
                        throw IllegalArgumentException("Підтримуються лише документи PDF, DOCX та TXT")
                    }

                    val id = UUID.randomUUID().toString()
                    val safeExt = ext.ifBlank {
                        when {
                            mime == "application/pdf" -> "pdf"
                            mime.contains("wordprocessingml") -> "docx"
                            else -> "txt"
                        }
                    }
                    val destFile = File(mediaDir, "doc_${id.take(8)}.$safeExt")

                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Не вдалося прочитати файл")

                    GeothermalMediaItem(
                        id = id,
                        displayName = originalName,
                        fileName = destFile.name,
                        filePath = destFile.absolutePath,
                        type = MediaType.DOCUMENT,
                        mimeType = mime,
                        objectName = targetObject,
                        sizeKb = (destFile.length() / 1024L).coerceAtLeast(1L),
                        addedAtMs = System.currentTimeMillis()
                    )
                }
                addAndPersist(item, "Документ «${item.displayName}» збережено для «$targetObject»")
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Помилка імпорту документа: ${e.localizedMessage}") }
            }
        }
    }

    // Створює демонстраційні фото, паспорт PDF і регламент DOCX для вибраного об'єкта.
    fun generateDemoMedia() {
        val targetObject = getTargetObjectForNewFile()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val created = withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()

                    // 1. Демо-фото схеми
                    val photoId = UUID.randomUUID().toString()
                    val photoFile = File(mediaDir, "demo_${photoId.take(8)}.jpg")
                    val bmp = Bitmap.createBitmap(960, 640, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(Color.rgb(240, 247, 246))
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

                    paint.color = Color.rgb(0, 105, 92)
                    c.drawRect(0f, 0f, 960f, 110f, paint)
                    paint.color = Color.WHITE
                    paint.textSize = 34f
                    c.drawText("Об'єкт: $targetObject", 32f, 68f, paint)

                    paint.color = Color.rgb(198, 75, 36)
                    c.drawRoundRect(80f, 190f, 340f, 470f, 24f, 24f, paint)
                    paint.color = Color.rgb(21, 101, 192)
                    c.drawRoundRect(580f, 190f, 880f, 470f, 24f, 24f, paint)
                    paint.color = Color.DKGRAY
                    paint.strokeWidth = 14f
                    c.drawLine(340f, 330f, 580f, 330f, paint)

                    paint.color = Color.WHITE
                    paint.textSize = 30f
                    c.drawText("Свердловина", 115f, 315f, paint)
                    c.drawText("T = 198 °C", 130f, 365f, paint)
                    c.drawText("Турбоблок", 640f, 315f, paint)
                    c.drawText("P = 2.4 МВт", 635f, 365f, paint)

                    FileOutputStream(photoFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    bmp.recycle()

                    val photoItem = GeothermalMediaItem(
                        id = photoId,
                        displayName = "Схема_${targetObject.take(12).replace(" ", "_")}.jpg",
                        fileName = photoFile.name,
                        filePath = photoFile.absolutePath,
                        type = MediaType.PHOTO,
                        mimeType = "image/jpeg",
                        objectName = targetObject,
                        sizeKb = (photoFile.length() / 1024L).coerceAtLeast(1L),
                        addedAtMs = now
                    )

                    // 2. Демо-паспорт PDF
                    val pdfId = UUID.randomUUID().toString()
                    val pdfFile = File(mediaDir, "demo_${pdfId.take(8)}.pdf")
                    val pdfDoc = PdfDocument()
                    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                    val page = pdfDoc.startPage(pageInfo)
                    val pc = page.canvas
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG)

                    tp.color = Color.rgb(31, 42, 48)
                    tp.textSize = 20f
                    tp.isFakeBoldText = true
                    pc.drawText("Технічний паспорт об'єкта", 48f, 70f, tp)

                    tp.isFakeBoldText = false
                    tp.textSize = 13f
                    val lines = listOf(
                        "Об'єкт: $targetObject",
                        "Тип установки: Бінарна геотермальна електростанція",
                        "Глибина видобувної свердловини: 2 150 м",
                        "Номінальна температура теплоносія: 185–210 °C",
                        "Робочий тиск на гирлі: 19.5 бар",
                        "Встановлена електрична потужність: 2 500 кВт",
                        "Стан обладнання: Штатна експлуатація"
                    )
                    lines.forEachIndexed { idx, line ->
                        pc.drawText(line, 48f, 125f + idx * 28f, tp)
                    }
                    pdfDoc.finishPage(page)
                    FileOutputStream(pdfFile).use { pdfDoc.writeTo(it) }
                    pdfDoc.close()

                    val pdfItem = GeothermalMediaItem(
                        id = pdfId,
                        displayName = "Паспорт_станції_2026.pdf",
                        fileName = pdfFile.name,
                        filePath = pdfFile.absolutePath,
                        type = MediaType.DOCUMENT,
                        mimeType = "application/pdf",
                        objectName = targetObject,
                        sizeKb = (pdfFile.length() / 1024L).coerceAtLeast(1L),
                        addedAtMs = now + 300L
                    )

                    // 3. Демо-регламент DOCX (валідний ZIP із word/document.xml)
                    val docxId = UUID.randomUUID().toString()
                    val docxFile = File(mediaDir, "demo_${docxId.take(8)}.docx")
                    writeMinimalDocx(
                        file = docxFile,
                        paragraphs = listOf(
                            "РЕГЛАМЕНТ ТЕХНІЧНОГО ОБСЛУГОВУВАННЯ",
                            "Об'єкт: $targetObject",
                            "1. Щозмінна перевірка тиску на гирлі свердловини (норма 12–28 бар).",
                            "2. Контроль температури теплоносія перед теплообмінником (150–225 °C).",
                            "3. Планова ревізія запобіжних клапанів та насосів зворотного закачування — раз на місяць.",
                            "4. У разі перегріву понад 235 °C активувати аварійне зниження відбору флюїду."
                        )
                    )

                    val docxItem = GeothermalMediaItem(
                        id = docxId,
                        displayName = "Регламент_обслуговування.docx",
                        fileName = docxFile.name,
                        filePath = docxFile.absolutePath,
                        type = MediaType.DOCUMENT,
                        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        objectName = targetObject,
                        sizeKb = (docxFile.length() / 1024L).coerceAtLeast(1L),
                        addedAtMs = now + 600L
                    )

                    listOf(photoItem, pdfItem, docxItem)
                }

                val updated = _uiState.value.items + created
                saveIndex(updated)
                _uiState.update {
                    it.copy(
                        items = updated,
                        isBusy = false,
                        statusMessage = "Додано демо-фото, PDF та DOCX для «$targetObject»"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Помилка генерації демо-файлів: ${e.localizedMessage}") }
            }
        }
    }

    private fun writeMinimalDocx(file: File, paragraphs: List<String>) {
        val escapedParagraphs = paragraphs.joinToString("") { p ->
            val safe = p.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            "<w:p><w:r><w:t>$safe</w:t></w:r></w:p>"
        }
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                <w:body>$escapedParagraphs</w:body>
            </w:document>
        """.trimIndent()
        val contentTypesXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="xml" ContentType="application/xml"/>
                <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(contentTypesXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    fun renameItem(itemId: String, newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            val updated = _uiState.value.items.map { item ->
                if (item.id == itemId) item.copy(displayName = cleaned) else item
            }
            saveIndex(updated)
            _uiState.update { it.copy(items = updated, statusMessage = "Назву оновлено на «$cleaned»") }
        }
    }

    fun deleteItem(item: GeothermalMediaItem) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                File(item.filePath).delete()
            }
            val updated = _uiState.value.items.filterNot { it.id == item.id }
            saveIndex(updated)
            _uiState.update { it.copy(items = updated, statusMessage = "Файл «${item.displayName}» видалено") }
        }
    }

    private suspend fun addAndPersist(item: GeothermalMediaItem, message: String) {
        val updated = _uiState.value.items + item
        saveIndex(updated)
        _uiState.update {
            it.copy(items = updated, isBusy = false, statusMessage = message, errorMessage = null)
        }
    }

    private fun loadSavedItems() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                if (!indexFile.exists()) return@withContext emptyList<GeothermalMediaItem>()
                runCatching {
                    val arr = JSONArray(indexFile.readText())
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val path = o.getString("filePath")
                            if (File(path).exists()) {
                                add(
                                    GeothermalMediaItem(
                                        id = o.getString("id"),
                                        displayName = o.getString("displayName"),
                                        fileName = o.getString("fileName"),
                                        filePath = path,
                                        type = MediaType.valueOf(o.getString("type")),
                                        mimeType = o.getString("mimeType"),
                                        objectName = o.getString("objectName").let { name ->
                                            if (name.equals(BEREHOVE_WELL, ignoreCase = true)) BEREHOVE_WELL else name
                                        },
                                        sizeKb = o.getLong("sizeKb"),
                                        addedAtMs = o.getLong("addedAtMs")
                                    )
                                )
                            }
                        }
                    }
                }.getOrDefault(emptyList())
            }
            _uiState.update { it.copy(items = loaded) }
        }
    }

    private suspend fun saveIndex(items: List<GeothermalMediaItem>) {
        withContext(Dispatchers.IO) {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("displayName", item.displayName)
                        put("fileName", item.fileName)
                        put("filePath", item.filePath)
                        put("type", item.type.name)
                        put("mimeType", item.mimeType)
                        put("objectName", item.objectName)
                        put("sizeKb", item.sizeKb)
                        put("addedAtMs", item.addedAtMs)
                    }
                )
            }
            indexFile.writeText(arr.toString(2))
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val cursor = getApplication<Application>().contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )
        return cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) it.getString(idx) else null
            } else null
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}