package com.amantran.app.ui.screens

import com.amantran.app.model.t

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
                title = t("Functions", "समारोह", "પ્રસંગો"),
                subtitle = t("Each guest's message lists only the functions they're invited to.", "हर मेहमान के संदेश में सिर्फ़ वही समारोह आते हैं जिनमें वे आमंत्रित हैं।", "દરેક મહેમાનના સંદેશમાં ફક્ત એ જ પ્રસંગો આવે છે જેમાં તેઓ આમંત્રિત છે."),
                trailing = { IconButton(onClick = { editingFunction = EventFunction(name = "") }) { Icon(Icons.Filled.Add, t("Add function", "समारोह जोड़ें", "પ્રસંગ ઉમેરો")) } },
            ) {
                if (project.functions.isEmpty()) {
                    Text(t("No functions yet. Optional: add Mehendi, Wedding and so on.", "अभी कोई समारोह नहीं। वैकल्पिक: मेहंदी, शादी आदि जोड़ें।", "હજી કોઈ પ્રસંગ નથી. વૈકલ્પિક: મહેંદી, લગ્ન વગેરે ઉમેરો."), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        IconButton(onClick = { deletingFunction = f }) { Icon(Icons.Filled.Delete, t("Delete ${f.name}", "${f.name} हटाएँ", "${f.name} કાઢો")) }
                    }
                }
                OutlinedButton(onClick = { editingFunction = EventFunction(name = "") }) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Add function", "समारोह जोड़ें", "પ્રસંગ ઉમેરો"))
                }
            }
        }

        item {
            Section(
                title = t("Groups", "समूह", "જૂથો"),
                subtitle = t("Guests in a group are invited to the same functions, with the same number of people (e.g. whole family, or 2).", "एक समूह के मेहमान एक जैसे समारोहों में, एक जितने लोगों के साथ आमंत्रित होते हैं (जैसे सपरिवार, या 2)।", "એક જૂથના મહેમાનો સરખા પ્રસંગોમાં, સરખી સંખ્યા સાથે આમંત્રિત થાય છે (જેમ કે સહપરિવાર, કે 2)."),
                trailing = { IconButton(onClick = { editingGroup = Group(name = "", functionIds = project.functions.map { it.id }.toSet()) }) { Icon(Icons.Filled.Add, t("Add group", "समूह जोड़ें", "જૂથ ઉમેરો")) } },
            ) {
                if (project.groups.isEmpty()) {
                    Text(t("No groups yet. Without groups, everyone is invited to every function.", "अभी कोई समूह नहीं। समूह के बिना हर कोई हर समारोह में आमंत्रित है।", "હજી કોઈ જૂથ નથી. જૂથ વિના દરેક જણ દરેક પ્રસંગમાં આમંત્રિત છે."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(t("Family", "परिवार", "પરિવાર") to "Whole family", t("Close family", "नज़दीकी परिवार", "નજીકનો પરિવાર") to "Whole family", t("Friends", "मित्र", "મિત્રો") to "2", t("Office", "ऑफ़िस", "ઓફિસ") to "1").forEach { (n, persons) ->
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
                        Text("${g.name.ifBlank { t("(no name)", "(नाम नहीं)", "(નામ નથી)") }}  ·  ${com.amantran.app.model.guestsCount(members)}", fontWeight = FontWeight.Medium)
                        val fn = project.functions.filter { it.id in g.functionIds }.joinToString(", ") { it.name }
                        Text(
                            listOf(
                                if (project.functions.isEmpty()) "" else t("Invited to: ", "आमंत्रित: ", "આમંત્રિત: ") + fn.ifBlank { t("no functions", "कोई समारोह नहीं", "કોઈ પ્રસંગ નથી") },
                                if (g.persons.isBlank()) "" else t("Persons: ${g.persons}", "व्यक्ति: ${g.persons}", "વ્યક્તિ: ${g.persons}"),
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
                        Text(t("Add group", "समूह जोड़ें", "જૂથ ઉમેરો"))
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Guests (${project.guests.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (project.groups.isNotEmpty()) {
                        TextButton(onClick = { selecting = !selecting; selected = emptySet() }) { Text(if (selecting) t("Done", "हो गया", "થઈ ગયું") else t("Put in groups", "समूह में रखें", "જૂથમાં મૂકો")) }
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(t("Search guests", "मेहमान खोजें", "મહેમાન શોધો")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (project.groups.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filter == ALL, onClick = { filter = ALL }, label = { Text(t("All", "सभी", "બધા")) })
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
                                Text(if (allShown) t("Untick shown", "दिखाए गए का टिक हटाएँ", "બતાવેલાની ટિક કાઢો") else t("Tick all ${shown.size}", "सभी ${shown.size} पर टिक करें", "બધા ${shown.size} પર ટિક કરો"))
                            }
                            Spacer(Modifier.weight(1f))
                            Box {
                                Button(enabled = selected.isNotEmpty(), onClick = { assignMenu = true }) { Text(t("Put ${selected.size} in…", "${selected.size} को इसमें रखें…", "${selected.size} ને આમાં મૂકો…")) }
                                DropdownMenu(expanded = assignMenu, onDismissRequest = { assignMenu = false }) {
                                    project.groups.forEach { g ->
                                        DropdownMenuItem(text = { Text(g.name) }, onClick = {
                                            vm.assignGroup(selected, g.id)
                                            vm.message(t("Put ${selected.size} in ${g.name}", "${selected.size} को ${g.name} में रखा", "${selected.size} ને ${g.name} માં મૂક્યા"))
                                            selected = emptySet(); assignMenu = false
                                        })
                                    }
                                    DropdownMenuItem(text = { Text(t("No group", "कोई समूह नहीं", "કોઈ જૂથ નથી")) }, onClick = { vm.assignGroup(selected, null); selected = emptySet(); assignMenu = false })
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
            title = t("Delete ${f.name}?", "${f.name} हटाएँ?", "${f.name} કાઢી નાખવું?"),
            text = t("It will be taken off every group and every guest's message.", "यह हर समूह और हर मेहमान के संदेश से हट जाएगा।", "તે દરેક જૂથ અને દરેક મહેમાનના સંદેશમાંથી નીકળી જશે."),
            confirmLabel = t("Delete", "हटाएँ", "કાઢો"),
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
                    Pill(group?.name ?: t("No group", "कोई समूह नहीं", "કોઈ જૂથ નથી"), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    if (persons != null) Text(t("Persons: $persons", "व्यक्ति: $persons", "વ્યક્તિ: $persons"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (project.functions.isNotEmpty()) {
                    Text(
                        (if (functions.isEmpty()) t("Not invited to any function", "किसी समारोह में आमंत्रित नहीं", "કોઈ પ્રસંગમાં આમંત્રિત નથી") else functions.joinToString(", ") { it.name }) +
                            if (guest.functionIds != null) t("  (own choice)", "  (अपनी पसंद)", "  (પોતાની પસંદ)") else "",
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
        title = { Text(if (initial.name.isEmpty()) t("New group", "नया समूह", "નવું જૂથ") else t("Edit group", "समूह बदलें", "જૂથ બદલો")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(t("Group name", "समूह का नाम", "જૂથનું નામ")) }, placeholder = { Text(t("College friends", "कॉलेज के मित्र", "કોલેજના મિત્રો")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (project.functions.isNotEmpty()) {
                    Text(t("Invited to", "आमंत्रित", "આમંત્રિત"), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        project.functions.forEach { f ->
                            val on = f.id in functions
                            FilterChip(selected = on, onClick = { functions = if (on) functions - f.id else functions + f.id }, label = { Text(f.name) })
                        }
                    }
                }
                OutlinedTextField(
                    value = persons, onValueChange = { persons = it },
                    label = { Text(t("How many are invited", "कितने लोग आमंत्रित", "કેટલા આમંત્રિત")) },
                    supportingText = { Text(t("Shown on the card's \"persons\" box and in {persons}. E.g. Whole family, or 2.", "कार्ड के \"व्यक्ति\" बॉक्स और {persons} में दिखता है। जैसे सपरिवार, या 2।", "કાર્ડના \"વ્યક્તિ\" બૉક્સ અને {persons} માં દેખાય છે. જેમ કે સહપરિવાર, કે 2.")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PERSONS_PICKS.forEach { p -> AssistChip(onClick = { persons = p }, label = { Text(p) }) }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(t("Delete group (guests stay in the list)", "समूह हटाएँ (मेहमान सूची में रहेंगे)", "જૂથ કાઢો (મહેમાનો યાદીમાં રહેશે)"), color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(initial.copy(name = name.trim(), persons = persons.trim(), functionIds = functions)) }) { Text(t("Save", "सहेजें", "સાચવો")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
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
                Text(t("Group", "समूह", "જૂથ"), style = MaterialTheme.typography.labelLarge)
                Box {
                    OutlinedButton(onClick = { groupMenu = true }) { Text(group?.name ?: t("No group", "कोई समूह नहीं", "કોઈ જૂથ નથી")) }
                    DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                        project.groups.forEach { g -> DropdownMenuItem(text = { Text(g.name) }, onClick = { vm.assignGroup(setOf(guest.id), g.id); groupMenu = false }) }
                        DropdownMenuItem(text = { Text(t("No group", "कोई समूह नहीं", "કોઈ જૂથ નથી")) }, onClick = { vm.assignGroup(setOf(guest.id), null); groupMenu = false })
                    }
                }
                if (project.functions.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Same functions as ${group?.name ?: "everyone"}", "${group?.name ?: "सबके"} जैसे समारोह", "${group?.name ?: "બધાના"} જેવા પ્રસંગો"), Modifier.weight(1f))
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
                    Text(t("Same persons as ${group?.name ?: "the card"}", "${group?.name ?: "कार्ड"} जितने व्यक्ति", "${group?.name ?: "કાર્ડ"} જેટલી વ્યક્તિ"), Modifier.weight(1f))
                    Switch(checked = guest.persons == null, onCheckedChange = { same ->
                        vm.updateGuest(guest.id) { it.copy(persons = if (same) null else ProjectLogic.personsFor(project, it).orEmpty()) }
                    })
                }
                if (guest.persons != null) {
                    var persons by remember(guest.id) { mutableStateOf(guest.persons) }
                    OutlinedTextField(
                        value = persons, onValueChange = { v -> persons = v; vm.updateGuest(guest.id) { it.copy(persons = v) } },
                        label = { Text(t("How many are invited", "कितने लोग आमंत्रित", "કેટલા આમંત્રિત")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PERSONS_PICKS.forEach { p -> AssistChip(onClick = { persons = p; vm.updateGuest(guest.id) { it.copy(persons = p) } }, label = { Text(p) }) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Done", "हो गया", "થઈ ગયું")) } },
    )
}
