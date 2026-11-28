package com.amantran.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import com.amantran.app.model.SlotKind
import com.amantran.app.model.TextAlign
import com.amantran.app.model.TextSlot
import com.amantran.app.platform.CardFonts
import com.amantran.app.platform.CardPainter
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.LocalSnackbar
import com.amantran.app.ui.components.Section
import kotlin.math.roundToInt

private val SWATCHES = listOf(
    0xFF7A1626, 0xFF000000, 0xFF3B2314, 0xFFB8860B, 0xFF1F3A68, 0xFF1E5631, 0xFFC0392B, 0xFFFFFFFF,
).map { it.toInt() }

/**
 * The card with each guest's text drawn on it, exactly as it will be sent. When [onMove] is
 * given, the host can drag a text box, or tap the card to move the selected box there.
 */
@Composable
fun SlotCanvas(
    preview: Bitmap,
    slots: List<TextSlot>,
    texts: Map<String, String>,
    modifier: Modifier = Modifier,
    selectedId: String? = null,
    zoom: Float = 1f,
    focus: Offset = Offset(0.5f, 0.5f),
    onSelect: (String) -> Unit = {},
    onMove: ((id: String, dx: Float, dy: Float) -> Unit)? = null,
    onTap: ((fx: Float, fy: Float) -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val pw = preview.width
    val ph = preview.height
    // Boxes of the drawn text in fractions of the card, filled in while drawing, for touch.
    val boxes = remember { HashMap<String, Rect>() }
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    val currentSlots by rememberUpdatedState(slots)
    val currentSelected by rememberUpdatedState(selectedId)
    val move by rememberUpdatedState(onMove)
    val tap by rememberUpdatedState(onTap)
    val select by rememberUpdatedState(onSelect)
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(pw.toFloat() / ph)
            .clip(RoundedCornerShape(6.dp))
            .clipToBounds(),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    transformOrigin = TransformOrigin(focus.x, focus.y)
                }
                .pointerInput(onMove != null) {
                    if (move == null) return@pointerInput
                    val slop = with(density) { 18.dp.toPx() }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val fx = down.position.x / w
                        val fy = down.position.y / h
                        val mx = slop / w
                        val my = slop / h
                        // The selected box wins when boxes overlap.
                        val order = currentSlots.sortedBy { if (it.id == currentSelected) 0 else 1 }
                        val hit = order.firstOrNull { s ->
                            val r = boxes[s.id] ?: return@firstOrNull false
                            fx in (r.left - mx)..(r.right + mx) && fy in (r.top - my)..(r.bottom + my)
                        }
                        if (hit != null) {
                            select(hit.id)
                            down.consume()
                            var last = down.position
                            drag(down.id) { change ->
                                val d = change.position - last
                                last = change.position
                                move?.invoke(hit.id, d.x / w, d.y / h)
                                change.consume()
                            }
                        } else {
                            val up = waitForUpOrCancellation()
                            if (up != null && (up.position - down.position).getDistance() < slop) {
                                tap?.invoke(up.position.x / w, up.position.y / h)
                            }
                        }
                    }
                },
        ) {
            val scale = size.width / pw
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                nc.save()
                nc.scale(scale, scale)
                nc.drawBitmap(preview, 0f, 0f, bitmapPaint)
                for (slot in slots) {
                    val text = texts[slot.id].orEmpty()
                    val drawn = CardPainter.draw(nc, context, slot, text, pw, ph)
                    val top = drawn?.top ?: (slot.y * ph - slot.size * pw * 0.6f)
                    val bottom = drawn?.bottom ?: (slot.y * ph + slot.size * pw * 0.6f)
                    boxes[slot.id] = Rect(slot.x - slot.width / 2, top / ph, slot.x + slot.width / 2, bottom / ph)
                }
                nc.restore()
            }
            if (onMove != null) {
                for (slot in slots) {
                    val r = boxes[slot.id] ?: continue
                    val rect = Rect(r.left * size.width, r.top * size.height, r.right * size.width, r.bottom * size.height).inflate(4.dp.toPx() / zoom)
                    val selected = slot.id == selectedId
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx() / zoom, 5.dp.toPx() / zoom))
                    // A white line under the coloured one keeps the box visible on dark and light cards.
                    drawRect(Color.White, rect.topLeft, Size(rect.width, rect.height), style = Stroke(width = (if (selected) 4.dp else 2.5.dp).toPx() / zoom))
                    drawRect(
                        if (selected) primary else Color(0xFF555555),
                        rect.topLeft,
                        Size(rect.width, rect.height),
                        style = Stroke(width = (if (selected) 2.dp else 1.dp).toPx() / zoom, pathEffect = dash),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NamePlacerScreen(vm: AppController, onDone: () -> Unit) {
    val project by vm.project.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf(project.nameSlot?.id ?: "name") }
    val longest = ProjectLogic.longestName(project)
    var sample by rememberSaveable { mutableStateOf(longest ?: AppController.PLACE_HINT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var focus by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var pickingColor by remember { mutableStateOf(false) }
    var addingText by remember { mutableStateOf(false) }
    val selected = project.slots.firstOrNull { it.id == selectedId } ?: project.nameSlot
    val texts = vm.texts(project, null, sample)

    fun setZoom(z: Float) {
        selected?.let { focus = Offset(it.x, it.y) }
        zoom = z
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Place the name", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Done, back to the card") }
                },
                actions = { TextButton(onClick = onDone) { Text("Done") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Button(onClick = onDone, modifier = Modifier.navigationBarsPadding().fillMaxWidth().padding(16.dp, 10.dp)) {
                    Icon(Icons.Filled.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Done · use this spot for every guest")
                }
            }
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val bmp = preview
        if (bmp == null || selected == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { Text("Choose your card first.") }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (pickingColor) "Tap the card on the colour you want."
                else "Drag the dotted box onto the blank on your card, or tap the card to move it there. Every guest's name goes in this same spot.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (pickingColor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SlotCanvas(
                preview = bmp,
                slots = project.slots,
                texts = texts,
                selectedId = selected.id,
                zoom = zoom,
                focus = focus,
                onSelect = { selectedId = it },
                onMove = { id, dx, dy ->
                    vm.updateSlot(id) { it.copy(x = (it.x + dx).coerceIn(0f, 1f), y = (it.y + dy).coerceIn(0f, 1f)) }
                },
                onTap = { fx, fy ->
                    if (pickingColor) {
                        val px = (fx * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                        val py = (fy * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                        val color = bmp.getPixel(px, py) or 0xFF000000.toInt()
                        vm.updateSlot(selected.id) { it.copy(color = color) }
                        pickingColor = false
                    } else {
                        vm.updateSlot(selected.id) { it.copy(x = fx.coerceIn(0f, 1f), y = fy.coerceIn(0f, 1f)) }
                    }
                },
            )

            // Fine moves and zoom.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val step = 0.004f
                FilledTonalIconButton(onClick = { vm.updateSlot(selected.id) { it.copy(x = (it.x - step).coerceIn(0f, 1f)) } }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Move left")
                }
                FilledTonalIconButton(onClick = { vm.updateSlot(selected.id) { it.copy(y = (it.y - step).coerceIn(0f, 1f)) } }) {
                    Icon(Icons.Filled.KeyboardArrowUp, "Move up")
                }
                FilledTonalIconButton(onClick = { vm.updateSlot(selected.id) { it.copy(y = (it.y + step).coerceIn(0f, 1f)) } }) {
                    Icon(Icons.Filled.KeyboardArrowDown, "Move down")
                }
                FilledTonalIconButton(onClick = { vm.updateSlot(selected.id) { it.copy(x = (it.x + step).coerceIn(0f, 1f)) } }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Move right")
                }
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = zoom > 1f,
                    onClick = { setZoom(if (zoom == 1f) 2f else if (zoom == 2f) 3f else 1f) },
                    label = { Text(if (zoom == 1f) "Zoom" else "${zoom.roundToInt()}×") },
                    leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(16.dp)) },
                )
            }

            // Which text box is being edited.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                project.slots.forEach { s ->
                    FilterChip(selected = s.id == selected.id, onClick = { selectedId = s.id }, label = { Text(s.label) })
                }
                AssistChip(onClick = { addingText = true }, label = { Text("Add text") }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
            }

            if (selected.kind == SlotKind.NAME) {
                OutlinedTextField(
                    value = sample,
                    onValueChange = { sample = it },
                    label = { Text("Preview with this name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Try your longest name to check it fits. Long names shrink to fit the box.") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (longest != null) AssistChip(onClick = { sample = longest }, label = { Text("Longest guest name") })
                    if (longest == null) AssistChip(onClick = { sample = "Shri Rameshbhai Patel & Family" }, label = { Text("Long name") })
                    AssistChip(onClick = { sample = "Raj Shah" }, label = { Text("Short name") })
                    AssistChip(onClick = { sample = "શ્રી રમેશભાઈ પટેલ" }, label = { Text("ગુજરાતી") })
                }
            } else {
                ExtraSlotFields(vm, project, selected, onRemoved = { selectedId = project.nameSlot?.id ?: "name" })
            }

            Section(title = "Size and space") {
                LabeledSlider("Text size", selected.size, 0.012f..0.12f) { v -> vm.updateSlot(selected.id) { it.copy(size = v) } }
                LabeledSlider("Width of the box", selected.width, 0.1f..1f) { v ->
                    vm.updateSlot(selected.id) { it.copy(width = v) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Long names may use two lines", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = selected.maxLines == 2, onCheckedChange = { on -> vm.updateSlot(selected.id) { it.copy(maxLines = if (on) 2 else 1) } })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TextAlign.LEFT to "Left", TextAlign.CENTER to "Centre", TextAlign.RIGHT to "Right").forEach { (a, label) ->
                        FilterChip(selected = selected.align == a, onClick = { vm.updateSlot(selected.id) { it.copy(align = a) } }, label = { Text(label) })
                    }
                }
            }

            Section(title = "Colour") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    SWATCHES.forEach { c ->
                        val on = selected.color == c
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { vm.updateSlot(selected.id) { it.copy(color = c) } },
                        )
                    }
                }
                FilterChip(
                    selected = pickingColor,
                    onClick = { pickingColor = !pickingColor },
                    label = { Text(if (pickingColor) "Tap the card to pick…" else "Pick colour from the card") },
                    leadingIcon = { Box(Modifier.size(16.dp).clip(CircleShape).background(Color(selected.color))) },
                )
            }

            Section(title = "Font", subtitle = "Each script has its own font, so English and Gujarati names both look right.") {
                val firstScript = CardFonts.scriptOf(texts[selected.id].orEmpty())
                val order = listOf(firstScript) + Lang.entries.filter { it != firstScript }
                order.forEach { script ->
                    Text(
                        when (script) {
                            Lang.EN -> "English names"
                            Lang.GU -> "Gujarati names"
                            Lang.HI -> "Hindi names"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CardFonts.forScript(script).forEach { f ->
                            FilterChip(
                                selected = selected.fonts[script] == f.key,
                                onClick = { vm.updateSlot(selected.id) { it.copy(fonts = it.fonts + (script to f.key)) } },
                                label = { Text(f.label) },
                            )
                        }
                    }
                }
            }

            OutlinedButton(onClick = {
                val fresh = if (selected.kind == SlotKind.NAME) TextSlot.defaultName(selected.color) else selected.copy(x = 0.5f, y = 0.5f)
                vm.updateSlot(selected.id) { fresh.copy(id = it.id, kind = it.kind, label = it.label, defaultValue = it.defaultValue, fonts = it.fonts) }
                zoom = 1f
            }) {
                Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset this box")
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (addingText) {
        AddTextDialog(
            project = project,
            onAdd = { label, value, kind ->
                selectedId = vm.addExtraSlot(label, value, kind)
                addingText = false
            },
            onDismiss = { addingText = false },
        )
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraSlotFields(vm: AppController, project: Project, slot: TextSlot, onRemoved: () -> Unit) {
    var value by remember(slot.id) { mutableStateOf(slot.defaultValue) }
    val persons = slot.kind == SlotKind.PERSONS
    OutlinedTextField(
        value = value,
        onValueChange = { new ->
            value = new
            vm.updateSlot(slot.id) { it.copy(defaultValue = new) }
        },
        label = { Text(if (persons) "Text when a guest has no group" else "Text for every guest") },
        supportingText = {
            Text(
                if (persons) "Each guest's group decides what this box says (e.g. Whole family, 2). Set it on the Functions & groups step."
                else "You can change it for one guest from the Send step (Edit for this guest).",
            )
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(onClick = { vm.removeSlot(slot.id); onRemoved() }) {
        Icon(Icons.Filled.Delete, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Remove this text box")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddTextDialog(project: Project, onAdd: (String, String, SlotKind) -> Unit, onDismiss: () -> Unit) {
    val suggestion = ProjectLogic.COUNT_DEFAULTS.getValue(project.cardLanguage)
    var kind by remember { mutableStateOf(SlotKind.PERSONS) }
    var label by remember { mutableStateOf("Persons invited") }
    var value by remember { mutableStateOf(suggestion) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add text to the card") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == SlotKind.PERSONS, onClick = { kind = SlotKind.PERSONS; label = "Persons invited" }, label = { Text("Persons invited") })
                    FilterChip(selected = kind == SlotKind.EXTRA, onClick = { kind = SlotKind.EXTRA; label = "Text" }, label = { Text("Other text") })
                }
                Text(
                    if (kind == SlotKind.PERSONS) "Shows how many are invited, from each guest's group: e.g. \"Whole family\" for Family, \"2\" for friends."
                    else "Any other text, the same for everyone unless you change it for one guest.",
                )
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Name of this box") }, singleLine = true)
                OutlinedTextField(
                    value = value, onValueChange = { value = it },
                    label = { Text(if (kind == SlotKind.PERSONS) "Text when a guest has no group" else "Text") },
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("સહપરિવાર", "सपरिवार", "Whole family", "2").forEach { s ->
                        AssistChip(onClick = { value = s }, label = { Text(s) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(label.trim(), value.trim(), kind) }, enabled = kind == SlotKind.PERSONS || value.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
