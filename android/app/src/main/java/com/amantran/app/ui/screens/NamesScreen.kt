package com.amantran.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amantran.app.logic.NameChips
import com.amantran.app.logic.Phone
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Guest
import com.amantran.app.model.Lang
import com.amantran.app.model.NameFlag
import com.amantran.app.model.Project
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Section
import com.amantran.app.ui.components.Tone

private fun needsLook(g: Guest, all: List<Guest>) = !g.reviewed || ProjectLogic.guestIssues(g, all).any { it in ProjectLogic.BLOCKING }

@Composable
fun NamesScreen(vm: AppController, project: Project) {
    val guests = project.guests
    val lookCount = guests.count { needsLook(it, guests) }
    var onlyLook by rememberSaveable { mutableStateOf(lookCount > 0) }
    var editingId by remember { mutableStateOf<String?>(null) }
    val shown = if (onlyLook) guests.filter { needsLook(it, guests) } else guests

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Names from contacts were cleaned up for the card (extra words like \"College\" removed). Tap a guest to change their name or number.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = onlyLook, onClick = { onlyLook = true }, label = { Text("Needs a look ($lookCount)") })
                    FilterChip(selected = !onlyLook, onClick = { onlyLook = false }, label = { Text("All (${guests.size})") })
                }
                if (lookCount > 0) {
                    TextButton(onClick = {
                        vm.update { p -> p.copy(guests = p.guests.map { g -> if (ProjectLogic.guestIssues(g, p.guests).none { it in ProjectLogic.BLOCKING }) g.copy(reviewed = true) else g }) }
                    }) { Text("Mark the rest as checked") }
                }
                ScriptSection(vm, project)
                if (shown.isEmpty()) Banner(if (onlyLook) "All names checked." else "No guests yet.", tone = Tone.GOOD)
            }
        }
        items(shown, key = { it.id }) { g ->
            NameRow(g, ProjectLogic.guestIssues(g, guests), onClick = { editingId = g.id })
        }
    }

    editingId?.let { id ->
        val guest = guests.firstOrNull { it.id == id }
        if (guest == null) {
            editingId = null
        } else {
            EditGuestDialog(
                guest = guest,
                onSave = { updated -> vm.updateGuest(id) { updated.copy(reviewed = true) }; editingId = null },
                onRemove = { vm.removeGuest(id); editingId = null },
                onDismiss = { editingId = null },
            )
        }
    }
}

@Composable
private fun ScriptSection(vm: AppController, project: Project) {
    Section(
        title = "Names in Gujarati or Hindi",
        subtitle = "For messages in Gujarati or Hindi, write every name in that script so it doesn't show in English. Free, on this phone; check them after.",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.convertNames(Lang.GU) }) { Text("ગુજરાતી") }
            OutlinedButton(onClick = { vm.convertNames(Lang.HI) }) { Text("हिन्दी") }
            if (project.guests.any { it.latinName != null }) TextButton(onClick = vm::restoreLatinNames) { Text("Back to English") }
        }
        val gu = project.guests.count { it.nativeNames[Lang.GU] != null }
        val hi = project.guests.count { it.nativeNames[Lang.HI] != null }
        if (gu + hi > 0) {
            Text("Written so far: ${gu} in ગુજરાતી, ${hi} in हिन्दी. Tap a guest to correct a spelling.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameRow(g: Guest, issues: List<String>, onClick: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(g.name.ifBlank { "(no name)" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (g.contactName.isNotBlank() && g.contactName != g.name) {
                    Text("In contacts: ${g.contactName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(g.phone.ifBlank { "No number" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // "First name only" stops mattering once the host adds a surname.
                val notes = issues + g.flags.filter { it != NameFlag.SINGLE_WORD || !g.name.trim().contains(' ') }.map { it.label }
                if (notes.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        notes.distinct().forEach { n ->
                            val blocking = n in ProjectLogic.BLOCKING || n == ProjectLogic.ISSUE_NOT_ON_WHATSAPP
                            Pill(
                                n,
                                if (blocking) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                if (blocking) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            val ok = g.reviewed && issues.none { it in ProjectLogic.BLOCKING }
            Icon(
                if (ok) Icons.Filled.CheckCircle else if (issues.any { it in ProjectLogic.BLOCKING }) Icons.Filled.Warning else Icons.Filled.Edit,
                contentDescription = if (ok) "Checked" else "Needs a look",
                tint = if (ok) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditGuestDialog(guest: Guest, onSave: (Guest) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(guest.name) }
    var phone by remember { mutableStateOf(guest.phone) }
    var notOnWhatsApp by remember { mutableStateOf(guest.onWhatsApp == false) }
    var nameGu by remember { mutableStateOf(guest.nativeNames[Lang.GU].orEmpty()) }
    var nameHi by remember { mutableStateOf(guest.nativeNames[Lang.HI].orEmpty()) }
    val check = Phone.check(phone)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit guest") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name on the card") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Shri", "Smt.", "Kum.", "Dr.").forEach { t ->
                        FilterChip(selected = NameChips.hasTitle(name, t), onClick = { name = NameChips.toggleTitle(name, t) }, label = { Text(t) })
                    }
                    listOf("bhai", "ben").forEach { h ->
                        FilterChip(selected = NameChips.hasHonorific(name, h), onClick = { name = NameChips.toggleHonorific(name, h) }, label = { Text(h) })
                    }
                    FilterChip(selected = NameChips.hasFamily(name), onClick = { name = NameChips.toggleFamily(name) }, label = { Text("& Family") })
                }
                if (guest.contactName.isNotBlank()) {
                    Text("Saved in contacts as: ${guest.contactName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (guest.flags.isNotEmpty()) {
                    Text(guest.flags.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it },
                    label = { Text("WhatsApp number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    supportingText = { Text(numberHint(check.status, phone.isBlank())) },
                    isError = !check.status.sendable,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = nameGu, onValueChange = { nameGu = it },
                    label = { Text("Name in ગુજરાતી (for Gujarati messages)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = nameHi, onValueChange = { nameHi = it },
                    label = { Text("Name in हिन्दी (for Hindi messages)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Not on WhatsApp", Modifier.weight(1f))
                    Switch(checked = notOnWhatsApp, onCheckedChange = { notOnWhatsApp = it })
                }
                TextButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Remove from the list", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val withPhone = if (phone.trim() != guest.phone) ProjectLogic.withPhone(guest, phone) else guest
                val wa = when {
                    notOnWhatsApp -> false
                    guest.onWhatsApp == false -> null
                    else -> guest.onWhatsApp
                }
                val native = buildMap {
                    nameGu.trim().takeIf { it.isNotEmpty() }?.let { put(Lang.GU, it) }
                    nameHi.trim().takeIf { it.isNotEmpty() }?.let { put(Lang.HI, it) }
                }
                onSave(withPhone.copy(name = name.replace(Regex("\\s+"), " ").trim(), onWhatsApp = wa, nativeNames = native))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
