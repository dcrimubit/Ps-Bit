package org.pstouch.modern

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Bundle
import android.widget.Toast
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.pstouch.core.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen() } }
    }
}

/** Layer pixels are stored by stable layer ID; history currently tracks metadata only. */
@Composable
private fun EditorScreen() {
    val context = LocalContext.current
    var history by remember { mutableStateOf(UnifiedEditorHistory(Document(1080, 1080))) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var document by remember { mutableStateOf(history.document) }
    val cachedPixels = remember { org.pstouch.core.ByteBudgetCache<String, Pair<Int, Bitmap>>(32L * 1024 * 1024) { it.second.allocationByteCount.toLong() } }
    val layerVersions = remember { mutableMapOf<String, Int>() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var showLayers by remember { mutableStateOf(true) }
    var activeTool by remember { mutableStateOf("Move") }
    var brushSize by remember { mutableFloatStateOf(24f) }
    var renderVersion by remember { mutableIntStateOf(0) }
    var lastPoint by remember { mutableStateOf(Offset.Zero) }
    var canvasWidth by remember { mutableFloatStateOf(1f) }
    var canvasHeight by remember { mutableFloatStateOf(1f) }
    fun toDocumentPoint(p: Offset): Offset {
        val scale = minOf(canvasWidth / document.width, canvasHeight / document.height) * zoom
        return Offset((p.x - (canvasWidth - document.width * scale) / 2f - panX) / scale,
            (p.y - (canvasHeight - document.height * scale) / 2f - panY) / scale)
    }
    fun ensurePixels(id: String): PixelLayer = history.ensureLayer(id)
    fun markChanged(id: String) {
        layerVersions[id] = (layerVersions[id] ?: 0) + 1
        renderVersion++
    }
    fun stroke(from: Offset, to: Offset) {
        val id = document.activeLayerId ?: return
        val pixels = ensurePixels(id)
        PixelBrush(pixels).segment(from.x, from.y, to.x, to.y, 0xff111111.toInt(),
            BrushSettings(size = brushSize, softness = 0.35f, opacity = 1f, flow = 1f), activeTool == "Eraser")
        markChanged(id)
    }
    fun snapshot(): SavedProject = SavedProject(document, document.layers.mapNotNull { layer ->
        history.layer(layer.id)?.let { layer.id to PixelLayer(it.width, it.height, it.pixels()) }
    }.toMap())
    fun notifyResult(result: Result<Unit>, label: String) {
        Toast.makeText(context, result.fold({ "$label berhasil" }, { "$label gagal: ${it.message}" }), Toast.LENGTH_LONG).show()
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null && !busy) {
            val project = snapshot()
            scope.launch {
                busy = true
                val result = runCatching { withContext(Dispatchers.IO) {
                    val tmp = Files.createTempFile(context.cacheDir.toPath(), "pstmx-", ".pstmx")
                    try {
                        ProjectStorage.save(tmp, project)
                        context.contentResolver.openOutputStream(uri, "w")?.use { output ->
                            Files.newInputStream(tmp).use { it.copyTo(output) }
                        } ?: error("Tidak dapat membuka file tujuan")
                    } finally { Files.deleteIfExists(tmp) }
                } }
                busy = false
                notifyResult(result, "Save")
            }
        }
    }
    val openPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) scope.launch {
            busy = true
            val result = runCatching { withContext(Dispatchers.IO) {
                val tmp = Files.createTempFile(context.cacheDir.toPath(), "pstmx-open-", ".pstmx")
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        Files.newOutputStream(tmp).use { input.copyTo(it) }
                    } ?: error("Tidak dapat membaca file")
                    ProjectStorage.load(tmp)
                } finally { Files.deleteIfExists(tmp) }
            } }
            result.onSuccess { project ->
                val next = UnifiedEditorHistory(project.document)
                project.pixels.forEach { (id, pixels) -> next.attachLayer(id, pixels) }
                cachedPixels.clear(); layerVersions.clear()
                history = next; document = next.document
                zoom = 1f; panX = 0f; panY = 0f; renderVersion++
            }
            busy = false
            notifyResult(result.map { Unit }, "Open")
        }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null && !busy) {
            val project = snapshot()
            scope.launch {
                busy = true
                val result = runCatching { withContext(Dispatchers.Default) {
                    val pixels = ProjectCompositor.flatten(project)
                    val bitmap = Bitmap.createBitmap(pixels, project.document.width, project.document.height, Bitmap.Config.ARGB_8888)
                    try {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri, "w")?.use { output ->
                                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "PNG encoding gagal" }
                            } ?: error("Tidak dapat membuka file tujuan")
                        }
                    } finally { bitmap.recycle() }
                } }
                busy = false
                notifyResult(result, "Export PNG")
            }
        }
    }
    fun execute(command: EditorCommand) { history.execute(command); document = history.document }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !busy) scope.launch {
            busy = true
            val result = runCatching {
                // Bound decode and pixel conversion happen off the UI thread.
                withContext(Dispatchers.IO) {
                    ImageImportPolicy.validateDocument(document.width, document.height)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        ?: error("Tidak dapat membaca gambar")
                    val sample = ImageImportPolicy.sampleSize(bounds.outWidth, bounds.outHeight)
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    } ?: error("Gagal decode gambar")
                    try {
                        val scaled = Bitmap.createScaledBitmap(decoded, document.width, document.height, true)
                        try {
                            val argb = IntArray(document.width * document.height)
                            scaled.getPixels(argb, 0, document.width, 0, 0, document.width, document.height)
                            PixelLayer(document.width, document.height, argb)
                        } finally { if (scaled !== decoded) scaled.recycle() }
                    } finally { decoded.recycle() }
                }
            }
            result.onSuccess { pixels ->
                val layer = Layer(name = "Photo ${document.layers.size + 1}")
                execute(AddLayer(layer))
                history.attachLayer(layer.id, pixels)
                layerVersions[layer.id] = 0
                renderVersion++
            }
            busy = false
            result.onFailure { error ->
                Toast.makeText(context, "Import gagal: ${error.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF17191C))) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { picker.launch("image/*") }, enabled = !busy) { Text("Import") }
            TextButton(onClick = { savePicker.launch("project.pstmx") }, enabled = !busy) { Text("Save") }
            TextButton(onClick = { openPicker.launch(arrayOf("application/octet-stream", "application/zip", "*/*")) }, enabled = !busy) { Text("Open") }
            TextButton(onClick = { exportPicker.launch("export.png") }, enabled = !busy) { Text("PNG") }
            TextButton(onClick = { execute(AddLayer(Layer(name = "Layer ${document.layers.size + 1}"))) }) { Text("+ Layer") }
            TextButton(onClick = { if (history.undo()) { document = history.document; document.layers.forEach { markChanged(it.id) } } }) { Text("Undo") }
            TextButton(onClick = { if (history.redo()) { document = history.document; document.layers.forEach { markChanged(it.id) } } }) { Text("Redo") }
            TextButton(onClick = { showLayers = !showLayers }) { Text("Layers") }
        }
        Row(Modifier.weight(1f)) {
            Canvas(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF292C31))
                .pointerInput(activeTool, zoom, panX, panY, document.activeLayerId, brushSize) {
                    canvasWidth = size.width.toFloat(); canvasHeight = size.height.toFloat()
                    if (activeTool == "Move") {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(0.2f, 12f)
                            panX += pan.x; panY += pan.y
                        }
                    } else {
                        detectDragGestures(
                            onDragStart = { p ->
                                document.activeLayerId?.let { id ->
                                    ensurePixels(id)
                                    history.beginStroke(id)
                                    lastPoint = toDocumentPoint(p)
                                    stroke(lastPoint, lastPoint)
                                }
                            },
                            onDragEnd = { if (document.activeLayerId != null) history.endStroke() },
                            onDragCancel = { history.cancelStroke(); document.activeLayerId?.let(::markChanged) },
                            onDrag = { change, _ ->
                                val next = toDocumentPoint(change.position)
                                stroke(lastPoint, next); lastPoint = next
                                change.consume()
                            }
                        )
                    }
                }) {
                val frame = renderVersion
                val scale = minOf(size.width / document.width, size.height / document.height) * zoom
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.save()
                    native.translate((size.width - document.width * scale) / 2 + panX,
                        (size.height - document.height * scale) / 2 + panY)
                    native.scale(scale, scale)
                    // Offscreen layer prevents blend operations affecting surrounding UI.
                    val checkpoint = native.saveLayer(0f, 0f, document.width.toFloat(), document.height.toFloat(), null)
                    document.layers.filter { it.visible }.forEach { layer ->
                        val pixels = history.layer(layer.id) ?: return@forEach
                        val version = layerVersions[layer.id] ?: 0
                        val cached = cachedPixels.get(layer.id)
                        val bitmap = if (cached != null && cached.first == version) cached.second else {
                            val updated = Bitmap.createBitmap(pixels.pixels(), pixels.width, pixels.height, Bitmap.Config.ARGB_8888)
                            cachedPixels.put(layer.id, version to updated)
                            updated
                        }
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                            xfermode = when (layer.blendMode) {
                                BlendMode.NORMAL -> null
                                BlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                                BlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                                BlendMode.OVERLAY -> null // not supported yet: explicitly fall back to normal
                            }
                        }
                        native.drawBitmap(bitmap, null, android.graphics.Rect(0, 0, document.width, document.height), paint)

                    }
                    native.restoreToCount(checkpoint)
                    native.restore()
                }
            }
            if (showLayers) {
                Column(Modifier.width(160.dp).fillMaxHeight().background(Color(0xFF202328))) {
                    Text("Layers", Modifier.padding(12.dp))
                    LazyColumn {
                        items(document.layers.reversed(), key = { it.id }) { layer ->
                            Column(Modifier.padding(4.dp)) {
                                TextButton(onClick = { execute(SelectLayer(layer.id)) }) {
                                    Text((if (document.activeLayerId == layer.id) "● " else "") + layer.name, maxLines = 2)
                                }
                                Row {
                                    TextButton(onClick = { execute(SetLayerVisibility(layer.id, !layer.visible)) }) {
                                        Text(if (layer.visible) "Visible" else "Hidden")
                                    }
                                }
                                var previewOpacity by remember(layer.id, layer.opacity) { mutableFloatStateOf(layer.opacity) }
                                Slider(value = previewOpacity, onValueChange = { previewOpacity = it },
                                    onValueChangeFinished = { execute(SetLayerOpacity(layer.id, previewOpacity)) })
                                Text("Opacity ${(previewOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Move", "Brush", "Eraser").forEach { tool ->
                TextButton(onClick = { activeTool = tool }) { Text(if (activeTool == tool) "● $tool" else tool) }
            }
            if (activeTool != "Move") {
                Slider(value = brushSize, onValueChange = { brushSize = it }, valueRange = 1f..100f,
                    modifier = Modifier.width(110.dp))
            }
        }
    }
}
