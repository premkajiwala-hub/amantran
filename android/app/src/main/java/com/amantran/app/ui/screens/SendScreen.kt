package com.amantran.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.amantran.app.model.TextSlot
import com.amantran.app.model.SlotKind
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableStateListOf
import com.amantran.app.ui.components.MessageBubble
import com.amantran.app.model.SlotTweak
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Guest
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus
import com.amantran.app.model.Step
import com.amantran.app.platform.NextGuestBubble
import com.amantran.app.platform.WhatsApp
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.FormattedMessageField
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Section
import com.amantran.app.ui.components.Tone
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun blockingIssue(g: Guest, all: List<Guest>): String? =
    ProjectLogic.guestIssues(g, all).firstOrNull { it in ProjectLogic.BLOCKING }

@Composable
fun SendScreen(vm: AppController, project: Project) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guests = project.guests
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by remember { mutableStateOf<String?>(null) }
    val installed = remember { WhatsApp.installedPackages(context) }
    var bubbleAllowed by remember { mutableStateOf(NextGuestBubble.canShow(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { bubbleAllowed = NextGuestBubble.canShow(context) }

    val sendable = guests.filter { blockingIssue(it, guests) == null }
    val sent = guests.count { it.sendStatus == SendStatus.SENT }
    val chosen = guests.firstOrNull { it.id == chosenId && it.sendStatus != SendStatus.SENT }
    val current = chosen ?: vm.nextToSend(project)

    fun open(g: Guest, direct: Boolean) {
        scope.launch { if (vm.openWhatsApp(context, g, direct)) chosenId = null }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$sent of ${guests.size} sent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(progress = { if (guests.isEmpty()) 0f else sent.toFloat() / guests.size }, modifier = Modifier.fillMaxWidth())
            }
        }
        if (installed.isEmpty()) {
            item { Banner("WhatsApp isn't installed on this phone. Install it to send the cards.", tone = Tone.WARNING) }
        } else if (installed.size > 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Send with", style = MaterialTheme.typography.labelLarge)
                    FilterChip(selected = project.whatsappPackage == Project.WHATSAPP, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP) } }, label = { Text("WhatsApp") })
                    FilterChip(selected = project.whatsappPackage == Project.WHATSAPP_BUSINESS, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP_BUSINESS) } }, label = { Text("Business") })
                }
            }
        }
        if (!bubbleAllowed && current != null) {
            item {
                Section(
                    title = "Send faster with the Next guest button",
                    subtitle = "A small Amantran panel floats over WhatsApp: after you tap Send there, tap \"Sent · next guest\" and the next chat opens. No switching back each time.",
                ) {
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }) { Text("Allow \"Display over other apps\"") }
                    Text(
                        "Find Amantran in the list and switch it on, then come back. Without it, Amantran asks \"Did it send?\" each time you return.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            if (current == null) {
                val skipped = guests.count { it.sendStatus == SendStatus.SKIPPED || it.sendStatus == SendStatus.NOT_ON_WHATSAPP }
                val blocked = guests.size - sendable.size
                Banner(
                    when {
                        guests.isEmpty() -> "No guests yet."
                        sent == guests.size -> "All cards sent. Wonderful!"
                        else -> "Everyone you can send to is done." +
                            (if (skipped > 0) " $skipped skipped — tap one below to send it now." else "") +
                            (if (blocked > 0) " $blocked need a fix on the Names step." else "")
                    },
                    tone = if (sent == guests.size && guests.isNotEmpty()) Tone.GOOD else Tone.INFO,
                )
            } else {
                Section(title = "Next: ${current.name}", subtitle = current.phone) {
                    Button(
                        onClick = { open(current, direct = true) },
                        enabled = installed.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, null)
                        Spacer(Modifier.width(10.dp))
                        Text("Send Message on WhatsApp")
                    }
                    Text(
                        if (bubbleAllowed) "WhatsApp opens their chat with the card and message ready. Tap Send there, then tap \"Sent · next guest\" on the Amantran panel."
                        else "WhatsApp opens their chat with the card and message ready. Tap Send there, then come back and confirm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.setSendStatus(current.id, SendStatus.SKIPPED); chosenId = null }, modifier = Modifier.weight(1f)) { Text("Skip") }
                        OutlinedButton(onClick = { vm.setSendStatus(current.id, SendStatus.NOT_ON_WHATSAPP); chosenId = null }, modifier = Modifier.weight(1f)) { Text("Not on WhatsApp") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("What they'll get", style = MaterialTheme.typography.labelLarge)
                        if (current.editedForThisGuest) Pill("Edited for this guest", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { editingId = current.id }) {
                            Icon(Icons.Filled.Edit, null, Modifier.padding(end = 6.dp))
                            Text("Edit")
                        }
                    }
                    GuestPreview(vm, project, current)
                    TextButton(onClick = { open(current, direct = false) }, enabled = installed.isNotEmpty()) {
                        Text("Chat didn't open? Pick the chat myself")
                    }
                }
            }
        }

        item { Text("All guests", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp)) }
        items(guests, key = { it.id }) { g ->
            SendRow(
                g = g,
                issue = blockingIssue(g, guests),
                isCurrent = g.id == current?.id,
                onPick = { chosenId = g.id },
                onEdit = { editingId = g.id },
                onStatus = { vm.setSendStatus(g.id, it) },
                onFix = { vm.goTo(Step.NAMES) },
            )
        }
    }

    editingId?.let { id ->
        project.guests.firstOrNull { it.id == id }?.let { g -> GuestEditDialog(vm, project, g, onDismiss = { editingId = null }) }
            ?: run { editingId = null }
    }
}

/** Asked when the host comes back from WhatsApp: only a "Yes" counts the guest as sent. */
@Composable
fun ConfirmSentDialog(name: String, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text("Did the card reach $name?") },
        text = { Text("Only tap Yes if you pressed Send in WhatsApp. If you backed out, they stay on the list to send later.") },
        confirmButton = { Button(onClick = { onAnswer(true) }) { Text("Yes, sent") } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text("No, not sent") } },
    )
}

/**
 * Changes one guest's card text and message without touching the template or anyone else.
 * Leaving a box as the template says keeps it following the template.
 */
@Composable
private fun GuestEditDialog(vm: AppController, project: Project, guest: Guest, onDismiss: () -> Unit) {
    val preview by vm.preview.collectAsStateWithLifecycle()
    val slotTexts = remember(guest.id) {
        project.slots.associate { it.id to mutableStateOf(ProjectLogic.slotText(project, it, guest, guest.name)) }
    }
    val tweaks = remember(guest.id) { mutableStateMapOf<String, SlotTweak>().apply { putAll(guest.slotTweaks) } }
    // Text boxes added to this guest's card only; their words live in defaultValue.
    val extras = remember(guest.id) { mutableStateListOf<TextSlot>().apply { addAll(guest.extraSlots) } }
    var selectedSlot by remember(guest.id) { mutableStateOf(project.nameSlot?.id ?: project.slots.firstOrNull()?.id) }
    var message by remember(guest.id) { mutableStateOf(TextFieldValue(ProjectLogic.messageFor(project, guest))) }

    fun edited(): Guest = guest.copy(
        cardOverrides = project.slots.mapNotNull { s ->
            val text = slotTexts.getValue(s.id).value
            if (text == ProjectLogic.templateSlotText(project, s, guest)) null else s.id to text
        }.toMap(),
        slotTweaks = tweaks.toMap(),
        extraSlots = extras.filter { it.defaultValue.isNotBlank() },
        messageOverride = message.text.takeIf { it != ProjectLogic.templateMessageFor(project, guest) },
    )

    fun extraIndex(id: String) = extras.indexOfFirst { it.id == id }

    /** Where a box is now on this guest's card: moved for them, or as the template has it. */
    fun place(id: String): SlotTweak? {
        extras.getOrNull(extraIndex(id))?.let { return SlotTweak(it.x, it.y, it.width, it.size) }
        return tweaks[id] ?: project.slots.firstOrNull { it.id == id }?.let { SlotTweak(it.x, it.y, it.width, it.size) }
    }

    fun setPlace(id: String, t: SlotTweak) {
        val i = extraIndex(id)
        if (i >= 0) extras[i] = extras[i].copy(x = t.x, y = t.y, width = t.width, size = t.size) else tweaks[id] = t
    }

    fun addText() {
        val base = ProjectLogic.slotsFor(project, edited()).let { all -> all.firstOrNull { it.id == selectedSlot } ?: all.firstOrNull() }
            ?: TextSlot.defaultName()
        val slot = base.copy(
            id = "own-" + System.currentTimeMillis(),
            kind = SlotKind.EXTRA,
            label = "Text ${extras.size + 1}",
            y = (base.y + 0.07f).coerceAtMost(0.95f),
            size = base.size * 0.7f,
            maxLines = 2,
            defaultValue = "Your text",
        )
        extras += slot
        selectedSlot = slot.id
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Text("Edit for ${guest.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Button(onClick = {
                        val g = edited()
                        vm.updateGuest(guest.id) {
                            it.copy(cardOverrides = g.cardOverrides, slotTweaks = g.slotTweaks, extraSlots = g.extraSlots, messageOverride = g.messageOverride)
                        }
                        onDismiss()
                    }) { Text("Save") }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Banner("Changes here are for ${guest.name} only. Your template and other guests stay the same.")
                    Section(title = "Their card", subtitle = "Drag any text to move it, or tap where it should go. Add text for this guest only.") {
                        val current = edited().copy(extraSlots = extras.toList())
                        val bmp = preview
                        if (bmp != null) {
                            SlotCanvas(
                                preview = bmp,
                                slots = ProjectLogic.slotsFor(project, current),
                                texts = project.slots.associate { it.id to slotTexts.getValue(it.id).value } + extras.associate { it.id to it.defaultValue },
                                selectedId = selectedSlot,
                                onSelect = { selectedSlot = it },
                                onMove = { id, dx, dy ->
                                    place(id)?.let { t -> setPlace(id, t.copy(x = (t.x + dx).coerceIn(0f, 1f), y = (t.y + dy).coerceIn(0f, 1f))) }
                                },
                                onTap = { fx, fy ->
                                    val id = selectedSlot ?: return@SlotCanvas
                                    place(id)?.let { t -> setPlace(id, t.copy(x = fx.coerceIn(0f, 1f), y = fy.coerceIn(0f, 1f))) }
                                },
                            )
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (project.slots + extras).forEach { s ->
                                FilterChip(selected = s.id == selectedSlot, onClick = { selectedSlot = s.id }, label = { Text(s.label) })
                            }
                            AssistChip(onClick = ::addText, label = { Text("Add text") }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
                        }
                        selectedSlot?.let { id ->
                            val i = extraIndex(id)
                            if (i >= 0) {
                                OutlinedTextField(
                                    value = extras[i].defaultValue,
                                    onValueChange = { v -> extraIndex(id).takeIf { it >= 0 }?.let { extras[it] = extras[it].copy(defaultValue = v) } },
                                    label = { Text("Text on this card") },
                                    placeholder = { Text("e.g. With love, Ramesh kaka") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                val state = slotTexts.getValue(id)
                                val label = project.slots.firstOrNull { it.id == id }?.label.orEmpty()
                                OutlinedTextField(value = state.value, onValueChange = { state.value = it }, label = { Text("$label on this card") }, modifier = Modifier.fillMaxWidth())
                            }
                            place(id)?.let { t ->
                                Text("Text size", style = MaterialTheme.typography.bodyMedium)
                                Slider(value = t.size.coerceIn(0.012f, 0.12f), onValueChange = { v -> setPlace(id, t.copy(size = v)) }, valueRange = 0.012f..0.12f)
                                Text("Width of the box", style = MaterialTheme.typography.bodyMedium)
                                Slider(value = t.width.coerceIn(0.1f, 1f), onValueChange = { v -> setPlace(id, t.copy(width = v)) }, valueRange = 0.1f..1f)
                            }
                            if (i >= 0) {
                                Text("Colour", style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    listOf(0xFF7A1626, 0xFF000000, 0xFFB8860B, 0xFF1F3A68, 0xFFFFFFFF).map { it.toInt() }.forEach { c ->
                                        Box(
                                            Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                                                .border(if (extras[i].color == c) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                                .clickable { extraIndex(id).takeIf { it >= 0 }?.let { extras[it] = extras[it].copy(color = c) } },
                                        )
                                    }
                                }
                                TextButton(onClick = {
                                    extras.removeAt(i)
                                    selectedSlot = project.nameSlot?.id ?: project.slots.firstOrNull()?.id
                                }) { Text("Remove this text", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                        OutlinedButton(onClick = {
                            tweaks.clear()
                            extras.clear()
                            selectedSlot = project.nameSlot?.id ?: project.slots.firstOrNull()?.id
                            project.slots.forEach { s -> slotTexts.getValue(s.id).value = ProjectLogic.templateSlotText(project, s, guest) }
                        }) { Text("Reset card to the template") }
                    }
                    Section(title = "Their message") {
                        FormattedMessageField(value = message, onChange = { message = it })
                        MessageBubble(message.text)
                        OutlinedButton(onClick = { message = TextFieldValue(ProjectLogic.templateMessageFor(project, guest)) }) {
                            Text("Reset message to the template")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SendRow(
    g: Guest,
    issue: String?,
    isCurrent: Boolean,
    onPick: () -> Unit,
    onEdit: () -> Unit,
    onStatus: (SendStatus) -> Unit,
    onFix: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isCurrent) colors.primaryContainer else colors.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().clickable(enabled = issue == null && g.sendStatus != SendStatus.SENT) { onPick() },
    ) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(g.name.ifBlank { "(no name)" }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        issue != null -> Pill(issue, colors.errorContainer, colors.onErrorContainer)
                        g.sendStatus == SendStatus.SENT -> Pill(
                            "Sent" + (g.sentAt?.let { " · " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: ""),
                            colors.tertiaryContainer, colors.onTertiaryContainer,
                        )
                        g.sendStatus == SendStatus.SKIPPED -> Pill("Skipped", colors.secondaryContainer, colors.onSecondaryContainer)
                        g.sendStatus == SendStatus.NOT_ON_WHATSAPP -> Pill("Not on WhatsApp", colors.secondaryContainer, colors.onSecondaryContainer)
                        isCurrent -> Pill("Next", colors.primary, colors.onPrimary)
                        else -> Pill("Waiting", colors.surfaceContainerHigh, colors.onSurfaceVariant)
                    }
                    if (g.editedForThisGuest) Pill("Edited", colors.secondaryContainer, colors.onSecondaryContainer)
                    Text(g.phone, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More for ${g.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (issue != null) {
                        DropdownMenuItem(text = { Text("Fix on the Names step") }, onClick = { menu = false; onFix() })
                    } else {
                        if (g.sendStatus != SendStatus.SENT) DropdownMenuItem(text = { Text("Send now") }, onClick = { menu = false; onPick() })
                        DropdownMenuItem(text = { Text("Edit card or message for this guest") }, onClick = { menu = false; onEdit() })
                        if (g.sendStatus != SendStatus.SENT) DropdownMenuItem(text = { Text("Mark as sent") }, onClick = { menu = false; onStatus(SendStatus.SENT) })
                        if (g.sendStatus != SendStatus.PENDING) DropdownMenuItem(text = { Text("Mark as not sent") }, onClick = { menu = false; onStatus(SendStatus.PENDING) })
                    }
                }
            }
        }
    }
}
