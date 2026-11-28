package com.amantran.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amantran.app.logic.Import
import com.amantran.app.logic.Phone
import com.amantran.app.model.Guest
import com.amantran.app.model.GuestSource
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.Project
import com.amantran.app.ui.AppController
import com.amantran.app.ui.ContactsState
import com.amantran.app.ui.Overlay
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.LocalSnackbar
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Section

@Composable
fun GuestsScreen(vm: AppController, project: Project) {
    var typing by remember { mutableStateOf(false) }
    var pasting by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(uri)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Section(title = "Add guests", subtitle = if (project.guests.isEmpty()) "Pick from your phone's contacts, or type them in." else "${project.guests.size} guests so far") {
                Button(onClick = { vm.openOverlay(Overlay.CONTACTS) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Person, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Choose from contacts")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { typing = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Type one")
                    }
                    OutlinedButton(onClick = { pasting = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Create, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste a list")
                    }
                }
                TextButton(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text("Import a contacts file (.vcf or .csv)") }
            }
        }
        if (project.guests.isEmpty()) {
            item { Banner("No guests yet. You'll check their names on the next step.") }
        } else {
            item { Text("Guest list", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
            items(project.guests, key = { it.id }) { g -> GuestLine(g, onRemove = { vm.removeGuest(g.id) }) }
        }
    }

    if (typing) {
        TypeGuestDialog(
            onAdd = { name, phone -> vm.reportAdded(vm.addGuests(listOf(Triple(name, phone, null)), GuestSource.MANUAL)) },
            onDismiss = { typing = false },
        )
    }
    if (pasting) {
        PasteDialog(
            onAdd = { text -> vm.reportAdded(vm.addImportRows(Import.pastedList(text))) },
            onDismiss = { pasting = false },
        )
    }
}

@Composable
fun WhatsAppMark(onWhatsApp: Boolean?) {
    when (onWhatsApp) {
        true -> Pill("WhatsApp", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        false -> Pill("Not on WhatsApp", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        null -> {}
    }
}

@Composable
private fun GuestLine(g: Guest, onRemove: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(g.name.ifBlank { g.contactName.ifBlank { "(no name)" } }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.phone.ifBlank { "No number" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    WhatsAppMark(g.onWhatsApp)
                }
            }
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Remove ${g.name}") }
        }
    }
}

fun numberHint(status: NumberStatus, blank: Boolean): String = when {
    blank -> "Type the number with or without +91"
    status == NumberStatus.ASSUMED_CC -> "Indian mobile, +91 added"
    status == NumberStatus.VALID -> "Looks right"
    status == NumberStatus.LANDLINE -> "This looks like a landline; WhatsApp may not work"
    status == NumberStatus.US -> "US number"
    status == NumberStatus.NEEDS_CC -> "Add the country code, e.g. +971 for Dubai"
    else -> "This number doesn't look right"
}

@Composable
private fun TypeGuestDialog(onAdd: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val check = Phone.check(phone)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a guest") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it }, label = { Text("WhatsApp number") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    supportingText = { Text(numberHint(check.status, phone.isBlank())) },
                    isError = phone.isNotBlank() && !check.status.sendable,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && phone.isNotBlank(), onClick = {
                onAdd(name, phone)
                name = ""
                phone = ""
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun PasteDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val rows = Import.pastedList(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste a list") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("One guest per line: name and number, in any order.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("Rajesh Patel 98765 43210\nNeha Shah, +91 91234 56789") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                )
                if (rows.isNotEmpty()) Text("${rows.size} guest${if (rows.size == 1) "" else "s"} found", style = MaterialTheme.typography.labelLarge)
            }
        },
        confirmButton = { TextButton(enabled = rows.isNotEmpty(), onClick = { onAdd(text); onDismiss() }) { Text("Add ${rows.size}") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactPickerScreen(vm: AppController, onBack: () -> Unit) {
    val context = LocalContext.current
    val project by vm.project.collectAsStateWithLifecycle()
    val state by vm.contacts.collectAsStateWithLifecycle()
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        asked = true
    }
    LaunchedEffect(granted) {
        if (granted) vm.loadContacts() else if (!asked) permission.launch(Manifest.permission.READ_CONTACTS)
    }

    var query by rememberSaveable { mutableStateOf("") }
    var whatsappOnly by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val added = remember(project.guests) { project.guests.mapNotNull { it.e164 }.toSet() }

    val loaded = state as? ContactsState.Loaded
    val onlyWa = whatsappOnly ?: (loaded?.whatsappInfoAvailable == true)
    val shown = remember(loaded, query, onlyWa) {
        val q = query.trim().lowercase()
        loaded?.rows.orEmpty().filter { r ->
            (!onlyWa || r.whatsapp) && (q.isEmpty() || r.name.lowercase().contains(q) || Phone.digits(r.number).contains(Phone.digits(q).ifEmpty { "\u0000" }))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Choose guests", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (loaded != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Button(
                        enabled = selected.isNotEmpty(),
                        onClick = {
                            val rows = loaded.rows.filter { it.key in selected }
                                .map { Triple(it.name, it.number, if (loaded.whatsappInfoAvailable) it.whatsapp else null) }
                            vm.reportAdded(vm.addGuests(rows, GuestSource.CONTACTS))
                            onBack()
                        },
                        modifier = Modifier.navigationBarsPadding().fillMaxWidth().padding(16.dp, 10.dp).height(48.dp),
                    ) { Text(if (selected.isEmpty()) "Tick the guests to add" else "Add ${selected.size} guest${if (selected.size == 1) "" else "s"}") }
                }
            }
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                !granted -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Amantran needs to read your contacts to list your guests. They stay on this phone.", style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { permission.launch(Manifest.permission.READ_CONTACTS) }) { Text("Allow contacts") }
                    if (asked) {
                        Text("If Android doesn't ask again, allow it in the app's settings: Permissions → Contacts.", style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        }) { Text("Open app settings") }
                    }
                }
                state is ContactsState.Failed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text((state as ContactsState.Failed).message)
                    Button(onClick = vm::loadContacts) { Text("Try again") }
                }
                loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    item {
                        Column(Modifier.padding(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = query, onValueChange = { query = it },
                                leadingIcon = { Icon(Icons.Filled.Search, null) },
                                placeholder = { Text("Search name or number") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (loaded.whatsappInfoAvailable) {
                                    FilterChip(selected = onlyWa, onClick = { whatsappOnly = !onlyWa }, label = { Text("On WhatsApp") })
                                }
                                val selectable = shown.filter { it.e164 !in added || it.e164 == null }.map { it.key }
                                val allOn = selectable.isNotEmpty() && selected.containsAll(selectable)
                                FilterChip(
                                    selected = allOn,
                                    onClick = { selected = if (allOn) selected - selectable.toSet() else selected + selectable },
                                    label = { Text(if (allOn) "Untick all" else "Tick all ${selectable.size}") },
                                )
                            }
                            if (!loaded.whatsappInfoAvailable) {
                                Text(
                                    "This phone doesn't show which contacts use WhatsApp, so all contacts are listed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("${shown.size} contacts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(shown, key = { it.key }) { r ->
                        val already = r.e164 != null && r.e164 in added
                        val on = r.key in selected
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = !already) { selected = if (on) selected - r.key else selected + r.key }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on || already, enabled = !already, onCheckedChange = { selected = if (on) selected - r.key else selected + r.key })
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(r.name.ifBlank { r.number }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        r.number + if (r.otherNumbers > 0) "  +${r.otherNumbers} more" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (already) Text("Added", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    else if (loaded.whatsappInfoAvailable && r.whatsapp) WhatsAppMark(true)
                                }
                            }
                        }
                        HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
