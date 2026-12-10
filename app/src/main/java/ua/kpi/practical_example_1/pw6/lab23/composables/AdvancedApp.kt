package ua.kpi.practical_example_1.pw6.lab23.composables

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Xml
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import ua.kpi.practical_example_1.pw6.lab23.model.GeothermalMediaItem
import ua.kpi.practical_example_1.pw6.lab23.model.MediaType
import ua.kpi.practical_example_1.pw6.lab23.viewmodel.GeothermalMediaViewModel
import ua.kpi.practical_example_1.pw6.lab23.viewmodel.MediaFilter
import ua.kpi.practical_example_1.pw6.lab23.viewmodel.MediaSort
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

private sealed interface PreviewState {
    data object Loading : PreviewState
    data class Photo(val file: File) : PreviewState
    data class Pdf(val bitmap: Bitmap, val pageCount: Int) : PreviewState
    data class Text(val content: String) : PreviewState
    data class Error(val message: String) : PreviewState
}

@Composable
fun AdvancedApp(viewModel: GeothermalMediaViewModel) {
    val state by viewModel.uiState.collectAsState()
    val visibleItems by remember(state) {
        derivedStateOf { viewModel.getVisibleItems(state) }
    }

    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    var previewItem by remember { mutableStateOf<GeothermalMediaItem?>(null) }
    var renameTarget by remember { mutableStateOf<GeothermalMediaItem?>(null) }
    var renameText by remember { mutableStateOf("") }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.importPhoto(it) }
    }

    val docLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.importDocument(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Text(
            text = "Фотографії та документи",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))

        // Фільтр за енергетичним об'єктом (включно з «Усі об'єкти»)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            viewModel.filterObjects.forEachIndexed { idx, obj ->
                val shortLabel = when (idx) {
                    0 -> "Усі"
                    1 -> "Св-1"
                    2 -> "Бінарний"
                    else -> "Турбіна №2"
                }
                FilterChip(
                    selected = state.selectedObject == obj,
                    onClick = { viewModel.selectObject(obj) },
                    label = { Text(shortLabel) }
                )
            }
        }
        Text(
            text = if (state.selectedObject == GeothermalMediaViewModel.ALL_OBJECTS) {
                "Показано: усі об'єкти (нові файли → ${viewModel.getTargetObjectForNewFile(state.selectedObject)})"
            } else {
                "Об'єкт: ${state.selectedObject}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { photoLauncher.launch("image/*") },
                modifier = Modifier.weight(1f)
            ) {
                Text("Додати фото")
            }
            Button(
                onClick = {
                    docLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "text/plain"
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Документ")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { viewModel.generateDemoMedia() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Створити зразки")
            }
            FilterChip(
                selected = state.isGridMode,
                onClick = { viewModel.toggleGridMode(!state.isGridMode) },
                label = { Text(if (state.isGridMode) "Сітка" else "Список") }
            )
        }

        // Фільтр за типом (працює одночасно з фільтром за об'єктом)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MediaFilter.entries.forEach { f ->
                FilterChip(
                    selected = state.filter == f,
                    onClick = { viewModel.setFilter(f) },
                    label = { Text(f.label) }
                )
            }
        }

        // Сортування
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MediaSort.entries.forEach { s ->
                FilterChip(
                    selected = state.sort == s,
                    onClick = { viewModel.setSort(s) },
                    label = { Text(s.label) }
                )
            }
        }

        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        }
        state.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        state.statusMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (visibleItems.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Немає файлів за вибраними фільтрами. Імпортуйте файл або створіть зразки.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (state.isGridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleItems, key = { it.id }) { item ->
                    MediaGridCard(
                        item = item,
                        onOpen = { previewItem = item },
                        onRename = {
                            renameTarget = item
                            renameText = item.displayName
                        },
                        onDelete = { viewModel.deleteItem(item) }
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleItems, key = { it.id }) { item ->
                    MediaListCard(
                        item = item,
                        dateText = dateFormat.format(Date(item.addedAtMs)),
                        onOpen = { previewItem = item },
                        onRename = {
                            renameTarget = item
                            renameText = item.displayName
                        },
                        onDelete = { viewModel.deleteItem(item) }
                    )
                }
            }
        }
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            dateText = dateFormat.format(Date(item.addedAtMs)),
            onDismiss = { previewItem = null }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Перейменувати файл") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Нова назва") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameItem(target.id, renameText)
                    renameTarget = null
                }) { Text("Зберегти") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Скасувати") }
            }
        )
    }
}

@Composable
private fun MediaListCard(
    item: GeothermalMediaItem,
    dateText: String,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.type == MediaType.PHOTO) {
                Image(
                    painter = rememberAsyncImagePainter(File(item.filePath)),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.fileName.substringAfterLast(".", "DOC").uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.type.label} • ${item.sizeKb} КБ • $dateText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = item.objectName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onRename, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                    Text("Назва")
                }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text("Видал.")
                }
            }
        }
    }
}

@Composable
private fun MediaGridCard(
    item: GeothermalMediaItem,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            if (item.type == MediaType.PHOTO) {
                Image(
                    painter = rememberAsyncImagePainter(File(item.filePath)),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.fileName.substringAfterLast(".", "DOC").uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.sizeKb} КБ • ${item.type.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onRename, contentPadding = PaddingValues(0.dp)) { Text("Назва") }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("Видал.") }
            }
        }
    }
}

@Composable
private fun MediaPreviewDialog(
    item: GeothermalMediaItem,
    dateText: String,
    onDismiss: () -> Unit
) {
    var pageIndex by remember(item.id) { mutableIntStateOf(0) }
    var previewState by remember(item.id, pageIndex) { mutableStateOf<PreviewState>(PreviewState.Loading) }

    LaunchedEffect(item.id, pageIndex) {
        previewState = PreviewState.Loading
        previewState = withContext(Dispatchers.IO) {
            loadPreviewContent(item, pageIndex)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${item.objectName} • ${item.sizeKb} КБ • $dateText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                when (val state = previewState) {
                    PreviewState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    is PreviewState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    is PreviewState.Photo -> {
                        Image(
                            painter = rememberAsyncImagePainter(state.file),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 380.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black)
                        )
                    }

                    is PreviewState.Pdf -> {
                        Image(
                            bitmap = state.bitmap.asImageBitmap(),
                            contentDescription = "PDF-сторінка",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(360.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                        )
                        if (state.pageCount > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { if (pageIndex > 0) pageIndex-- },
                                    enabled = pageIndex > 0
                                ) { Text("◀") }
                                Text("Сторінка ${pageIndex + 1} / ${state.pageCount}")
                                OutlinedButton(
                                    onClick = { if (pageIndex < state.pageCount - 1) pageIndex++ },
                                    enabled = pageIndex < state.pageCount - 1
                                ) { Text("▶") }
                            }
                        }
                    }

                    is PreviewState.Text -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.content,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 340.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Закрити")
                }
            }
        }
    }
}

private fun loadPreviewContent(item: GeothermalMediaItem, pageIndex: Int): PreviewState {
    val file = File(item.filePath)
    if (!file.exists() || !file.canRead()) {
        return PreviewState.Error("Файл відсутній або недоступний для читання.")
    }

    val lowerPath = item.filePath.lowercase(Locale.US)
    val isPdf = item.mimeType == "application/pdf" || lowerPath.endsWith(".pdf")
    val isDocx = item.mimeType.contains("wordprocessingml") || lowerPath.endsWith(".docx")
    val isTxt = item.mimeType == "text/plain" || lowerPath.endsWith(".txt")

    return when {
        item.type == MediaType.PHOTO -> {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                PreviewState.Photo(file)
            } else {
                PreviewState.Error("Не вдалося відкрити зображення: файл пошкоджений.")
            }
        }

        isPdf -> renderPdfPageSafe(file, pageIndex)

        isDocx -> readDocxTextSafe(file)

        isTxt -> runCatching {
            val text = file.readText(Charsets.UTF_8).trim()
            if (text.isEmpty()) PreviewState.Text("(Текстовий файл порожній)")
            else PreviewState.Text(text.take(6000))
        }.getOrElse {
            PreviewState.Error("Помилка читання TXT-файла: ${it.localizedMessage}")
        }

        else -> PreviewState.Error("Попередній перегляд для формату ${item.mimeType} не підтримується.")
    }
}

private fun renderPdfPageSafe(file: File, pageIndex: Int): PreviewState {
    return runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                if (count <= 0) {
                    return PreviewState.Error("PDF-документ не містить сторінок.")
                }
                val safeIndex = pageIndex.coerceIn(0, count - 1)
                renderer.openPage(safeIndex).use { page ->
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(bmp)
                    canvas.drawColor(AndroidColor.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    PreviewState.Pdf(bmp, count)
                }
            }
        }
    }.getOrElse {
        PreviewState.Error("Не вдалося відкрити PDF-документ: файл пошкоджений або має некоректний формат.")
    }
}

// ZipFile відкриває word/document.xml, а XmlPullParser витягує текст без оформлення.
private fun readDocxTextSafe(file: File): PreviewState {
    return runCatching {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml")
                ?: return PreviewState.Error("Некоректний DOCX: відсутній word/document.xml.")

            val sb = StringBuilder()
            zip.getInputStream(entry).use { input ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                parser.setInput(input, "UTF-8")

                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            when (parser.name) {
                                "t" -> sb.append(parser.nextText())
                                "tab" -> sb.append("\t")
                                "br" -> sb.append("\n")
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "p" && sb.isNotEmpty() && !sb.endsWith("\n")) {
                                sb.append("\n\n")
                            }
                        }
                    }
                    eventType = parser.next()
                }
            }
            val result = sb.toString().trim()
            if (result.isEmpty()) PreviewState.Text("(DOCX-документ не містить тексту)")
            else PreviewState.Text(result.take(8000))
        }
    }.getOrElse {
        PreviewState.Error("Не вдалося прочитати DOCX-файл: архів або XML пошкоджені.")
    }
}