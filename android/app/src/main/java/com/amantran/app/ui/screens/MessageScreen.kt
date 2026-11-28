package com.amantran.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import com.amantran.app.ui.components.Tone
import com.amantran.app.ui.components.Banner
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.Templates
import com.amantran.app.model.Guest
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.CardPicture
import com.amantran.app.ui.components.ConfirmDialog
import com.amantran.app.ui.components.FormattedMessageField
import com.amantran.app.ui.components.MessageBubble
import com.amantran.app.ui.components.Section

/** What the host is doing with a tag: inserting it into the message, or just setting its value. */
private data class TagRequest(val key: String, val insert: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageScreen(vm: AppController, project: Project) {
    val edits by vm.edits.collectAsStateWithLifecycle()
    var switchTo by remember { mutableStateOf<Pair<Lang, Boolean>?>(null) }
    var translateTo by remember { mutableStateOf<Lang?>(null) }
    val missingNames = ProjectLogic.namesMissingScript(project).size
    val sampleGuest = project.guests.firstOrNull() ?: ProjectLogic.sampleGuest(project)

    fun loadTemplate(lang: Lang, simple: Boolean) {
        val body = (if (simple) Templates.SIMPLE else Templates.DEFAULTS).getValue(lang)
        vm.update { p -> p.copy(message = p.message.copy(language = lang, body = body, edited = false)) }
        vm.bumpEdits()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Section(title = "Language", subtitle = "Sent with every card as the photo's caption.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Lang.entries.forEach { lang ->
                    FilterChip(
                        selected = project.message.language == lang,
                        onClick = {
                            if (lang == project.message.language) return@FilterChip
                            // The host's own words are translated; the ready-made message is swapped.
                            if (project.message.edited) translateTo = lang else loadTemplate(lang, simple = false)
                        },
                        label = { Text(lang.native) },
                    )
                }
            }
            Text("Ready-made messages", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (project.message.edited) switchTo = project.message.language to false else loadTemplate(project.message.language, false) }) {
                    Text("Detailed")
                }
                OutlinedButton(onClick = { if (project.message.edited) switchTo = project.message.language to true else loadTemplate(project.message.language, true) }) {
                    Text("Simple (name only)")
                }
            }
            if (missingNames > 0) {
                val lang = project.message.language
                Banner("$missingNames guest name${if (missingNames == 1) " is" else "s are"} still in English letters, so they'd show in English inside this ${lang.english} message.", tone = Tone.WARNING)
                Button(onClick = { vm.convertNames(lang, onlyMissing = true) }) { Text("Write names in ${lang.native}") }
                Text("Free, on this phone. Check the names afterwards on the Names step.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        key(edits, project.message.language) {
            MessageEditor(vm, project, sampleGuest)
        }

        Section(
            title = "How it looks",
            subtitle = if (project.guests.isEmpty()) "An example guest, ${sampleGuest.name}" else "For ${sampleGuest.name}",
        ) {
            GuestPreview(vm, project, sampleGuest)
        }
    }

    switchTo?.let { (lang, simple) ->
        ConfirmDialog(
            title = "Replace your message?",
            text = "This replaces the message you wrote with the ready-made ${if (simple) "simple" else "detailed"} ${lang.english} one.",
            confirmLabel = "Replace",
            onConfirm = { loadTemplate(lang, simple) },
            onDismiss = { switchTo = null },
            dismissLabel = "Keep mine",
        )
    }

    translateTo?.let { lang ->
        AlertDialog(
            onDismissRequest = { translateTo = null },
            title = { Text("Switch to ${lang.native}?") },
            text = {
                Text("Translate the message you wrote into ${lang.english}, or start from the ready-made ${lang.english} message. Guests' names are written in ${lang.native} too.")
            },
            confirmButton = { TextButton(onClick = { translateTo = null; vm.translateMessage(lang) }) { Text("Translate mine") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { translateTo = null }) { Text("Cancel") }
                    TextButton(onClick = {
                        translateTo = null
                        loadTemplate(lang, simple = false)
                        if (ProjectLogic.namesMissingScript(project, lang).isNotEmpty()) vm.convertNames(lang, onlyMissing = true)
                    }) { Text("Ready-made") }
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageEditor(vm: AppController, project: Project, sampleGuest: Guest) {
    var field by remember { mutableStateOf(TextFieldValue(project.message.body)) }
    var request by remember { mutableStateOf<TagRequest?>(null) }
    var addingOwn by remember { mutableStateOf(false) }

    fun push(v: TextFieldValue) {
        field = v
        vm.update { p -> p.copy(message = p.message.copy(body = v.text, edited = true)) }
    }

    fun insertTag(key: String) {
        val token = "{$key}"
        val sel = field.selection
        push(TextFieldValue(field.text.replaceRange(sel.min, sel.max, token), TextRange(sel.min + token.length)))
    }

    Section(title = "Message", subtitle = "Words in {curly brackets} are tags: each one is replaced for every guest. Tap a tag below to see what it does.") {
        FormattedMessageField(
            value = field,
            onChange = ::push,
        )
        Text("Insert a tag", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Templates.PLACEHOLDERS.forEach { ph ->
                // A tag already in the message only needs its value; tapping it doesn't add a copy.
                AssistChip(onClick = { request = TagRequest(ph.key, insert = ph.key !in Templates.tagsIn(field.text)) }, label = { Text(ph.label) })
            }
            project.tagValues.keys.filter { Templates.placeholder(it) == null }.forEach { k ->
                AssistChip(onClick = { request = TagRequest(k, insert = k !in Templates.tagsIn(field.text)) }, label = { Text("{$k}") })
            }
            AssistChip(onClick = { addingOwn = true }, label = { Text("Your own") }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
        }
        TextButton(onClick = {
            val lang = project.message.language
            vm.update { p -> p.copy(message = p.message.copy(body = Templates.DEFAULTS.getValue(lang), edited = false)) }
            vm.bumpEdits()
        }) { Text("Reset to the ready-made message") }
    }

    TagValuesSection(project, field.text, onEdit = { request = TagRequest(it, insert = false) })

    request?.let { r ->
        TagDialog(
            project = project,
            key = r.key,
            sampleGuest = sampleGuest,
            insert = r.insert,
            onDone = { value ->
                if (value != null) vm.setTagValue(r.key, value)
                if (r.insert) insertTag(r.key)
                request = null
            },
            onDismiss = { request = null },
        )
    }
    if (addingOwn) {
        OwnTagDialog(
            onAdd = { label, value ->
                val key = Templates.keyFor(label)
                vm.setTagValue(key, value)
                insertTag(key)
                addingOwn = false
            },
            onDismiss = { addingOwn = false },
        )
    }
}

/** Every tag used in the message, with what it will say, so nothing is left blank by mistake. */
@Composable
private fun TagValuesSection(project: Project, body: String, onEdit: (String) -> Unit) {
    val tags = Templates.tagsIn(body)
    if (tags.isEmpty()) return
    val missing = ProjectLogic.tagsMissingValues(project, body).toSet()
    Section(title = "Tags in your message", subtitle = "Tap one to change its value.") {
        tags.forEachIndexed { i, key ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val ph = Templates.placeholder(key)
            val value = project.tagValues[key].orEmpty()
            val shows = when {
                key in missing -> "No value yet — tap to fill in"
                ph != null && ph.auto && !(ph.fallbackValue && value.isNotBlank() && project.functions.isEmpty()) -> autoSummary(key, project)
                else -> value
            }
            Row(Modifier.fillMaxWidth().clickable { onEdit(key) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (key in missing) Icons.Filled.Warning else Icons.Filled.Info,
                    null,
                    tint = if (key in missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("{$key}  ${ph?.label ?: "Your own"}", fontWeight = FontWeight.Medium)
                    Text(shows, style = MaterialTheme.typography.bodySmall, color = if (key in missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun autoSummary(key: String, project: Project): String = when (key) {
    "name" -> "Each guest's own name"
    "functions" -> "Each guest's own functions"
    "date" -> "Date of each guest's first function"
    "venue" -> "Place of each guest's first function"
    "persons" -> "From each guest's group"
    else -> project.tagValues[key].orEmpty()
}

/**
 * Explains one tag in plain words, shows it replaced in a sample sentence, and asks for its
 * value when the host has to give one.
 */
@Composable
private fun TagDialog(project: Project, key: String, sampleGuest: Guest, insert: Boolean, onDone: (String?) -> Unit, onDismiss: () -> Unit) {
    val ph = Templates.placeholder(key)
    val needsValue = ph == null || !ph.auto || (ph.fallbackValue && project.functions.isEmpty())
    var value by remember { mutableStateOf(project.tagValues[key].orEmpty()) }
    val vars = ProjectLogic.messageVars(project.copy(tagValues = project.tagValues + (key to value)), sampleGuest)
    val shown = vars[key].orEmpty().ifBlank { if (needsValue) "" else ph?.example.orEmpty() }
    val sentence = when (key) {
        "name" -> "Dear {name},"
        "couple" -> "the wedding of {couple}"
        "functions" -> "You're invited to {functions}."
        "date" -> "starting {date}"
        "venue" -> "at {venue}"
        "persons" -> "Invited: {persons}"
        "host" -> "— {host}"
        else -> "… {$key} …"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ph?.label ?: "{$key}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(ph?.description ?: "Your own detail. Type it once; every message uses it.")
                if (needsValue) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(ph?.label ?: "Value") },
                        placeholder = { Text(ph?.example ?: "") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Example", style = MaterialTheme.typography.labelLarge)
                Text("In your message:  $sentence", style = MaterialTheme.typography.bodyMedium)
                MessageBubble(sentence.replace("{$key}", shown.ifBlank { "…" }))
                if (needsValue && value.isBlank()) {
                    Text("Without a value, this tag is left out of the message.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(if (needsValue) value.trim() else null) }) { Text(if (insert) "Insert" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun OwnTagDialog(onAdd: (String, String) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add your own detail") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("For anything else you want in the message, like a dress code or a contact number. It's the same for every guest.")
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("What it is") }, placeholder = { Text("Dress code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("What it says") }, placeholder = { Text("Traditional") }, modifier = Modifier.fillMaxWidth())
                if (label.isNotBlank()) {
                    Text("It will appear in your message as {${Templates.keyFor(label)}}.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(enabled = label.isNotBlank() && value.isNotBlank(), onClick = { onAdd(label, value.trim()) }) { Text("Insert") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A guest's card and message, as they'll receive them. */
@Composable
fun GuestPreview(vm: AppController, project: Project, guest: Guest) {
    val bitmap by produceState<Bitmap?>(null, guest, project.slots, project.groups, project.card?.revision) {
        value = vm.guestPreview(guest)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row {
            Spacer(Modifier.weight(0.15f))
            CardPicture(bitmap, Modifier.weight(0.7f), aspect = project.card?.let { it.width.toFloat() / it.height })
            Spacer(Modifier.weight(0.15f))
        }
        MessageBubble(ProjectLogic.messageFor(project, guest))
    }
}
