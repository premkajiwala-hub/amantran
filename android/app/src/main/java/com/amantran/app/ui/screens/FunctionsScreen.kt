package com.amantran.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.EventFunction
import com.amantran.app.model.Group
import com.amantran.app.model.Guest
import com.amantran.app.model.Project
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.ConfirmDialog
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Section

/** Ways to say how many people are invited, offered as quick picks. */
val PERSONS_PICKS = listOf("Whole family", "સહપરિવાર", "सपरिवार", "1", "2", "2 people")

private const val ALL = "__all"
private const val NONE = "__none"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FunctionsScreen(vm: AppController, project: Project) {
    var editingFunction by remember { mutableStateOf<EventFunction?>(null) }
    var deletingFunction by remember { mutableStateOf<EventFunction?>(null) }
    var editingGroup by remember { mutableStateOf<Group?>(null) }
    var editingGuest by remember { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var assignMenu by remember { mutableStateOf(false) }

    val q = query.trim().lowercase()
    val shown = project.guests.filter { g ->
        (filter == ALL || (filter == NONE && g.groupId == null) || g.groupId == filter) &&
            (q.isEmpty() || g.name.lowercase().contains(q) || g.contactName.lowercase().contains(q))
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Section(
                title = "Functions",
                subtitle = "Each guest's message lists only the functions they're invited to.",
                trailing = { IconButton(onClick = { editingFunction = EventFunction(name = "") }) { Icon(Icons.Filled.Add, "Add function") } },
            ) {
                if (project.functions.isEmpty()) {
                    Text("No functions yet. Optional: add Mehendi, Wedding and so on.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                project.functions.forEachIndexed { i, f ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().clickable { editingFunction = f }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, fontWeight = FontWeight.Medium)
                            val details = listOf(ProjectLogic.functionWhen(f), listOf(f.venue, f.address).filter { it.isNotBlank() }.joinToString(", "))
                                .filter { it.isNotBlank() }
                            details.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        IconButton(onClick = { deletingFunction = f }) { Icon(Icons.Filled.Delete, "Delete ${f.name}") }
                    }
                }
                OutlinedButton(onClick = { editingFunction = EventFunction(name = "") }) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add function")
                }
            }
        }

        item {
            Section(
                title = "Groups",
                subtitle = "Guests in a group are invited to the same functions, with the same number of people (e.g. whole family, or 2).",
                trailing = { IconButton(onClick = { editingGroup = Group(name = "", functionIds = project.functions.map { it.id }.toSet()) }) { Icon(Icons.Filled.Add, "Add group") } },
            ) {
                if (project.groups.isEmpty()) {
                    Text("No groups yet. Without groups, everyone is invited to every function.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Family" to "Whole family", "Close family" to "Whole family", "Friends" to "2", "Office" to "1").forEach { (n, persons) ->
                            AssistChip(
                                onClick = { vm.saveGroup(Group(name = n, persons = persons, functionIds = project.functions.map { it.id }.toSet())) },
                                label = { Text("+ $n") },
                            )
                        }
                    }
                }
                project.groups.forEachIndexed { i, g ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val members = project.guests.count { it.groupId == g.id }
                    Column(Modifier.fillMaxWidth().clickable { editingGroup = g }.padding(vertical = 6.dp)) {
                        Text("${g.name.ifBlank { "(no name)" }}  ·  $members guest${if (members == 1) "" else "s"}", fontWeight = FontWeight.Medium)
                        val fn = project.functions.filter { it.id in g.functionIds }.joinToString(", ") { it.name }
                        Text(
                            listOf(
                                if (project.functions.isEmpty()) "" else "Invited to: " + fn.ifBlank { "no functions" },
                                if (g.persons.isBlank()) "" else "Persons: ${g.persons}",
                            ).filter { it.isNotEmpty() }.joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (project.groups.isNotEmpty()) {
                    OutlinedButton(onClick = { editingGroup = Group(name = "", functionIds = project.functions.map { it.id }.toSet()) }) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add group")
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Guests (${project.guests.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (project.groups.isNotEmpty()) {
                        TextButton(onClick = { selecting = !selecting; selected = emptySet() }) { Text(if (selecting) "Done" else "Put in groups") }
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text("Search guests") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (project.groups.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filter == ALL, onClick = { filter = ALL }, label = { Text("All") })
                        FilterChip(selected = filter == NONE, onClick = { filter = NONE }, label = { Text("No group (${project.guests.count { it.groupId == null }})") })
                        project.groups.forEach { g ->
                            FilterChip(selected = filter == g.id, onClick = { filter = g.id }, label = { Text("${g.name} (${project.guests.count { it.groupId == g.id }})") })
                        }
                    }
                }
                if (selecting) {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val allShown = shown.isNotEmpty() && shown.all { it.id in selected }
                            TextButton(onClick = { selected = if (allShown) selected - shown.map { it.id }.toSet() else selected + shown.map { it.id } }) {
                                Text(if (allShown) "Untick shown" else "Tick all ${shown.size}")
                            }
                            Spacer(Modifier.weight(1f))
                            Box {
                                Button(enabled = selected.isNotEmpty(), onClick = { assignMenu = true }) { Text("Put ${selected.size} in…") }
                                DropdownMenu(expanded = assignMenu, onDismissRequest = { assignMenu = false }) {
                                    project.groups.forEach { g ->
                                        DropdownMenuItem(text = { Text(g.name) }, onClick = {
                                            vm.assignGroup(selected, g.id)
                                            vm.message("Put ${selected.size} guest${if (selected.size == 1) "" else "s"} in ${g.name}")
                                            selected = emptySet(); assignMenu = false
                                        })
                                    }
                                    DropdownMenuItem(text = { Text("No group") }, onClick = { vm.assignGroup(selected, null); selected = emptySet(); assignMenu = false })
                                }
                            }
                        }
                    }
                }
            }
        }

        items(shown, key = { it.id }) { g ->
            GuestInviteRow(
                project = project,
                guest = g,
                selecting = selecting,
                checked = g.id in selected,
                onClick = {
                    if (selecting) selected = if (g.id in selected) selected - g.id else selected + g.id
                    else editingGuest = g.id
                },
            )
        }
    }

    editingFunction?.let { f ->
        FunctionDialog(initial = f, onSave = { vm.saveFunction(it); editingFunction = null }, onDismiss = { editingFunction = null })
    }
    deletingFunction?.let { f ->
        ConfirmDialog(
            title = "Delete ${f.name}?",
            text = "It will be taken off every group and every guest's message.",
            confirmLabel = "Delete",
            onConfirm = { vm.removeFunction(f.id) },
            onDismiss = { deletingFunction = null },
        )
    }
    editingGroup?.let { g ->
        GroupDialog(
            project = project,
            initial = g,
            onSave = { vm.saveGroup(it); editingGroup = null },
            onDelete = if (project.groups.any { it.id == g.id }) ({ vm.removeGroup(g.id); editingGroup = null }) else null,
            onDismiss = { editingGroup = null },
        )
    }
    editingGuest?.let { id ->
        project.guests.firstOrNull { it.id == id }?.let { g ->
            GuestInviteDialog(vm, project, g, onDismiss = { editingGuest = null })
        } ?: run { editingGuest = null }
    }
}

@Composable
private fun GuestInviteRow(project: Project, guest: Guest, selecting: Boolean, checked: Boolean, onClick: () -> Unit) {
    val group = project.group(guest.groupId)
    val functions = ProjectLogic.functionsFor(project, guest)
    val persons = ProjectLogic.personsFor(project, guest)
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selecting) Checkbox(checked = checked, onCheckedChange = { onClick() })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(guest.name.ifBlank { guest.phone }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(group?.name ?: "No group", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    if (persons != null) Text("Persons: $persons", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (project.functions.isNotEmpty()) {
                    Text(
                        (if (functions.isEmpty()) "Not invited to any function" else functions.joinToString(", ") { it.name }) +
                            if (guest.functionIds != null) "  (own choice)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (functions.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupDialog(project: Project, initial: Group, onSave: (Group) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var persons by remember { mutableStateOf(initial.persons) }
    var functions by remember { mutableStateOf(initial.functionIds) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.name.isEmpty()) "New group" else "Edit group") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Group name") }, placeholder = { Text("College friends") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (project.functions.isNotEmpty()) {
                    Text("Invited to", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        project.functions.forEach { f ->
                            val on = f.id in functions
                            FilterChip(selected = on, onClick = { functions = if (on) functions - f.id else functions + f.id }, label = { Text(f.name) })
                        }
                    }
                }
                OutlinedTextField(
                    value = persons, onValueChange = { persons = it },
                    label = { Text("How many are invited") },
                    supportingText = { Text("Shown on the card's \"persons\" box and in {persons}. E.g. Whole family, or 2.") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PERSONS_PICKS.forEach { p -> AssistChip(onClick = { persons = p }, label = { Text(p) }) }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete group (guests stay in the list)", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(initial.copy(name = name.trim(), persons = persons.trim(), functionIds = functions)) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuestInviteDialog(vm: AppController, project: Project, guest: Guest, onDismiss: () -> Unit) {
    val group = project.group(guest.groupId)
    var groupMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(guest.name.ifBlank { guest.phone }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Group", style = MaterialTheme.typography.labelLarge)
                Box {
                    OutlinedButton(onClick = { groupMenu = true }) { Text(group?.name ?: "No group") }
                    DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                        project.groups.forEach { g -> DropdownMenuItem(text = { Text(g.name) }, onClick = { vm.assignGroup(setOf(guest.id), g.id); groupMenu = false }) }
                        DropdownMenuItem(text = { Text("No group") }, onClick = { vm.assignGroup(setOf(guest.id), null); groupMenu = false })
                    }
                }
                if (project.functions.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Same functions as ${group?.name ?: "everyone"}", Modifier.weight(1f))
                        Switch(checked = guest.functionIds == null, onCheckedChange = { same ->
                            vm.updateGuest(guest.id) { it.copy(functionIds = if (same) null else ProjectLogic.functionsFor(project, it).map { f -> f.id }.toSet()) }
                        })
                    }
                    val current = ProjectLogic.functionsFor(project, guest).map { it.id }.toSet()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        project.functions.forEach { f ->
                            val on = f.id in current
                            FilterChip(
                                selected = on,
                                enabled = guest.functionIds != null,
                                onClick = { vm.updateGuest(guest.id) { it.copy(functionIds = if (on) current - f.id else current + f.id) } },
                                label = { Text(f.name) },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Same persons as ${group?.name ?: "the card"}", Modifier.weight(1f))
                    Switch(checked = guest.persons == null, onCheckedChange = { same ->
                        vm.updateGuest(guest.id) { it.copy(persons = if (same) null else ProjectLogic.personsFor(project, it).orEmpty()) }
                    })
                }
                if (guest.persons != null) {
                    var persons by remember(guest.id) { mutableStateOf(guest.persons) }
                    OutlinedTextField(
                        value = persons, onValueChange = { v -> persons = v; vm.updateGuest(guest.id) { it.copy(persons = v) } },
                        label = { Text("How many are invited") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PERSONS_PICKS.forEach { p -> AssistChip(onClick = { persons = p; vm.updateGuest(guest.id) { it.copy(persons = p) } }, label = { Text(p) }) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
