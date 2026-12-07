package com.amantran.app.ui.screens

import com.amantran.app.model.t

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
import com.amantran.app.ui.components.Tone

@Composable
fun GuestsScreen(vm: AppController, project: Project) {
    var typing by remember { mutableStateOf(false) }
    var pasting by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(uri)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Section(title = t("Add guests", "मेहमान जोड़ें", "મહેમાનો ઉમેરો"), subtitle = if (project.guests.isEmpty()) t("Pick from your phone's contacts, or type them in.", "फ़ोन के कॉन्टैक्ट से चुनें, या टाइप करें।", "ફોનના કોન્ટેક્ટમાંથી પસંદ કરો, અથવા ટાઇપ કરો.") else t("${project.guests.size} guests so far", "अब तक ${project.guests.size} मेहमान", "અત્યાર સુધી ${project.guests.size} મહેમાન")) {
                Button(onClick = { vm.openOverlay(Overlay.CONTACTS) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Person, null)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Choose from contacts", "कॉन्टैक्ट से चुनें", "કોન્ટેક્ટમાંથી પસંદ કરો"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { typing = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("Type one", "एक टाइप करें", "એક ટાઇપ કરો"))
                    }
                    OutlinedButton(onClick = { pasting = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Create, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("Paste a list", "सूची पेस्ट करें", "યાદી પેસ્ટ કરો"))
                    }
                }
                TextButton(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text(t("Import a contacts file (.vcf or .csv)", "कॉन्टैक्ट फ़ाइल लाएँ (.vcf या .csv)", "કોન્ટેક્ટ ફાઇલ લાવો (.vcf કે .csv)")) }
            }
        }
        if (project.guests.isEmpty()) {
            item { Banner(t("No guests yet. You'll check their names on the next step.", "अभी कोई मेहमान नहीं। अगले चरण में उनके नाम जाँचेंगे।", "હજી કોઈ મહેમાન નથી. આગળના પગલામાં તેમનાં નામ તપાસશો.")) }
        } else {
            item {
                Banner(
                    t(
                        "Green WhatsApp means the number is on WhatsApp. Names and numbers that need a look are shown on the next step.",
                        "हरा WhatsApp मतलब नंबर WhatsApp पर है। जिन नाम या नंबर को देखना ज़रूरी है, वे अगले चरण में दिखेंगे।",
                        "લીલું WhatsApp એટલે નંબર WhatsApp પર છે. જે નામ કે નંબર જોવાં જરૂરી છે તે આગળના પગલામાં દેખાશે.",
                    ),
                    tone = Tone.TIP,
                )
            }
            item { Text(t("Guest list", "मेहमानों की सूची", "મહેમાનોની યાદી"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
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
        true -> Pill(t("WhatsApp", "WhatsApp", "WhatsApp"), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        false -> Pill(t("Not on WhatsApp", "WhatsApp पर नहीं", "WhatsApp પર નથી"), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        null -> {}
    }
}

@Composable
private fun GuestLine(g: Guest, onRemove: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(g.name.ifBlank { g.contactName.ifBlank { t("(no name)", "(नाम नहीं)", "(નામ નથી)") } }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.phone.ifBlank { t("No number", "नंबर नहीं", "નંબર નથી") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    WhatsAppMark(g.onWhatsApp)
                }
            }
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = t("Remove ${g.name}", "${g.name} हटाएँ", "${g.name} કાઢો")) }
        }
    }
}

fun numberHint(status: NumberStatus, blank: Boolean): String = when {
    blank -> t("Type the number with or without +91", "नंबर +91 के साथ या बिना लिखें", "નંબર +91 સાથે કે વગર લખો")
    status == NumberStatus.ASSUMED_CC -> t("Indian mobile, +91 added", "भारतीय मोबाइल, +91 जोड़ा गया", "ભારતીય મોબાઇલ, +91 ઉમેરાયો")
    status == NumberStatus.VALID -> t("Looks right", "सही लगता है", "બરાબર લાગે છે")
    status == NumberStatus.LANDLINE -> t("This looks like a landline, which can't get WhatsApp. Use their mobile number.", "यह लैंडलाइन लगता है, उस पर WhatsApp नहीं आता। उनका मोबाइल नंबर लिखें।", "આ લેન્ડલાઇન લાગે છે, તેના પર WhatsApp નથી આવતું. તેમનો મોબાઇલ નંબર લખો.")
    status == NumberStatus.US -> t("US number", "अमेरिका का नंबर", "અમેરિકાનો નંબર")
    status == NumberStatus.NEEDS_CC -> t("Add the country code, e.g. +1 for the US, +971 for Dubai", "देश का कोड जोड़ें, जैसे अमेरिका के लिए +1, दुबई के लिए +971", "દેશનો કોડ ઉમેરો, જેમ કે અમેરિકા માટે +1, દુબઈ માટે +971")
    else -> t("This number doesn't look right", "यह नंबर सही नहीं लगता", "આ નંબર બરાબર લાગતો નથી")
}

@Composable
private fun TypeGuestDialog(onAdd: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val check = Phone.check(phone)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Add a guest", "मेहमान जोड़ें", "મહેમાન ઉમેરો")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text(t("Name", "नाम", "નામ")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it }, label = { Text(t("WhatsApp number", "WhatsApp नंबर", "WhatsApp નંબર")) }, singleLine = true,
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
            }) { Text(t("Add", "जोड़ें", "ઉમેરો")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Done", "हो गया", "થઈ ગયું")) } },
    )
}

@Composable
private fun PasteDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val rows = Import.pastedList(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Paste a list", "सूची पेस्ट करें", "યાદી પેસ્ટ કરો")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("One guest per line: name and number, in any order.", "हर लाइन में एक मेहमान: नाम और नंबर, किसी भी क्रम में।", "દરેક લીટીમાં એક મહેમાન: નામ અને નંબર, કોઈ પણ ક્રમમાં."), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("Rajesh Patel 98765 43210\nNeha Shah, +91 91234 56789") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                )
                if (rows.isNotEmpty()) Text(t("${rows.size} found", "${rows.size} मिले", "${rows.size} મળ્યા"), style = MaterialTheme.typography.labelLarge)
            }
        },
        confirmButton = { TextButton(enabled = rows.isNotEmpty(), onClick = { onAdd(text); onDismiss() }) { Text(t("Add ${rows.size}", "${rows.size} जोड़ें", "${rows.size} ઉમેરો")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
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
                title = { Text(t("Choose guests", "मेहमान चुनें", "મહેમાનો પસંદ કરો"), fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Back", "पीछे", "પાછળ")) } },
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
                    ) { Text(if (selected.isEmpty()) t("Tick the guests to add", "जोड़ने के लिए मेहमानों पर टिक करें", "ઉમેરવા માટે મહેમાનો પર ટિક કરો") else t("Add ${selected.size} guests", "${selected.size} मेहमान जोड़ें", "${selected.size} મહેમાન ઉમેરો")) }
                }
            }
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                !granted -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(t("Amantran needs to read your contacts to list your guests. They stay on this phone.", "मेहमानों की सूची के लिए Amantran को आपके कॉन्टैक्ट पढ़ने होंगे। वे इसी फ़ोन में रहते हैं।", "મહેમાનોની યાદી માટે Amantran ને તમારા કોન્ટેક્ટ વાંચવા પડશે. તે આ જ ફોનમાં રહે છે."), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { permission.launch(Manifest.permission.READ_CONTACTS) }) { Text(t("Allow contacts", "कॉन्टैक्ट की अनुमति दें", "કોન્ટેક્ટની પરવાનગી આપો")) }
                    if (asked) {
                        Text(t("If Android doesn't ask again, allow it in the app's settings: Permissions → Contacts.", "अगर Android दोबारा न पूछे, तो ऐप सेटिंग में अनुमति दें: Permissions → Contacts।", "જો Android ફરી ન પૂછે, તો એપ સેટિંગમાં પરવાનગી આપો: Permissions → Contacts."), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        }) { Text(t("Open app settings", "ऐप सेटिंग खोलें", "એપ સેટિંગ ખોલો")) }
                    }
                }
                state is ContactsState.Failed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text((state as ContactsState.Failed).message)
                    Button(onClick = vm::loadContacts) { Text(t("Try again", "फिर से कोशिश करें", "ફરી પ્રયત્ન કરો")) }
                }
                loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    item {
                        Column(Modifier.padding(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = query, onValueChange = { query = it },
                                leadingIcon = { Icon(Icons.Filled.Search, null) },
                                placeholder = { Text(t("Search name or number", "नाम या नंबर खोजें", "નામ કે નંબર શોધો")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (loaded.whatsappInfoAvailable) {
                                    FilterChip(selected = onlyWa, onClick = { whatsappOnly = !onlyWa }, label = { Text(t("On WhatsApp", "WhatsApp पर", "WhatsApp પર")) })
                                }
                                val selectable = shown.filter { it.e164 !in added || it.e164 == null }.map { it.key }
                                val allOn = selectable.isNotEmpty() && selected.containsAll(selectable)
                                FilterChip(
                                    selected = allOn,
                                    onClick = { selected = if (allOn) selected - selectable.toSet() else selected + selectable },
                                    label = { Text(if (allOn) t("Untick all", "सबका टिक हटाएँ", "બધાની ટિક કાઢો") else t("Tick all ${selectable.size}", "सभी ${selectable.size} पर टिक करें", "બધા ${selectable.size} પર ટિક કરો")) },
                                )
                            }
                            if (!loaded.whatsappInfoAvailable) {
                                Text(
                                    t("This phone doesn't show which contacts use WhatsApp, so all contacts are listed.", "यह फ़ोन नहीं बताता कि कौन WhatsApp पर है, इसलिए सभी कॉन्टैक्ट दिखाए गए हैं।", "આ ફોન બતાવતો નથી કે કોણ WhatsApp પર છે, એટલે બધા કોન્ટેક્ટ બતાવ્યા છે."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(t("${shown.size} contacts", "${shown.size} कॉन्टैक्ट", "${shown.size} કોન્ટેક્ટ"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        r.number + if (r.otherNumbers > 0) t("  +${r.otherNumbers} more", "  +${r.otherNumbers} और", "  +${r.otherNumbers} વધુ") else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (already) Text(t("Added", "जोड़ा गया", "ઉમેરાયું"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
