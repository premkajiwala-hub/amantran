package com.amantran.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Guest
import com.amantran.app.model.Project
import com.amantran.app.model.Step
import com.amantran.app.model.TextSlot
import com.amantran.app.ui.AppViewModel
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.Section

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FunctionsScreen(vm: AppViewModel, project: Project) {
    val edits by vm.edits.collectAsStateWithLifecycle()
    val functions = project.functions
    val extras = project.extraSlots

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (functions.isEmpty() && extras.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Banner("No functions listed, so everyone gets the same card and message. That's fine — tap Next.")
                    OutlinedButton(onClick = { vm.goTo(Step.CARD) }) { Text("Add functions on the Card step") }
                }
            }
            return@LazyColumn
        }
        if (functions.isNotEmpty()) {
            item {
                Section(title = "Everyone at once", subtitle = "Then change single guests below, e.g. Mehendi only for close family.") {
                    functions.forEach { f ->
                        val count = project.guests.count { f.id in it.functionIds }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.name, fontWeight = FontWeight.Medium)
                                Text("$count of ${project.guests.size} invited", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { vm.update { p -> p.copy(guests = p.guests.map { it.copy(functionIds = it.functionIds + f.id) }) } }) { Text("All") }
                            TextButton(onClick = { vm.update { p -> p.copy(guests = p.guests.map { it.copy(functionIds = it.functionIds - f.id) }) } }) { Text("None") }
                        }
                    }
                }
            }
        }
        items(project.guests, key = { it.id }) { g ->
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(g.name.ifBlank { g.phone }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (functions.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            functions.forEach { f ->
                                val on = f.id in g.functionIds
                                FilterChip(
                                    selected = on,
                                    onClick = { vm.updateGuest(g.id) { it.copy(functionIds = if (on) it.functionIds - f.id else it.functionIds + f.id) } },
                                    label = { Text(f.name) },
                                )
                            }
                        }
                        if (g.functionIds.none { id -> functions.any { it.id == id } }) {
                            Text("Not invited to any function", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    extras.forEach { slot -> key(edits, slot.id) { ExtraField(vm, g, slot) } }
                }
            }
        }
    }
}

@Composable
private fun ExtraField(vm: AppViewModel, g: Guest, slot: TextSlot) {
    var value by remember { mutableStateOf(g.extras[slot.id] ?: slot.defaultValue) }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it; vm.updateGuest(g.id) { gg -> gg.copy(extras = gg.extras + (slot.id to it)) } },
        label = { Text(slot.label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The functions line shown in previews: "Mehendi, Wedding". */
fun invitedText(project: Project, g: Guest): String = ProjectLogic.messageVars(project, g)["functions"].orEmpty()
