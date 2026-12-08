package com.amantran.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amantran.app.logic.Phone
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Guest
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import com.amantran.app.model.Step
import com.amantran.app.model.guestsCount
import com.amantran.app.model.t
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Tone
import com.amantran.app.ui.theme.Palette

/**
 * Puts every guest into one language: they get that language's message, and their name in its
 * letters on the card and in the caption.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguagesScreen(vm: AppController, project: Project) {
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<Lang?>(null) }
    var ticked by remember { mutableStateOf(setOf<String>()) }
    var fixing by remember { mutableStateOf<String?>(null) }
    val guests = project.guests
    val counts = ProjectLogic.languageCounts(project)
    // Guests removed meanwhile drop out of the ticks.
    val selected = ticked.filter { id -> guests.any { it.id == id } }.toSet()

    val shown = remember(guests, query, group) {
        val q = query.trim().lowercase()
        val digits = Phone.digits(q)
        guests.filter { g ->
            (group == null || g.language == group) && (
                q.isEmpty() ||
                    g.name.lowercase().contains(q) ||
                    g.contactName.lowercase().contains(q) ||
                    ProjectLogic.nameIn(g, g.language).lowercase().contains(q) ||
                    (digits.isNotEmpty() && Phone.digits(g.phone).contains(digits))
                )
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                t(
                    "Each guest gets the message in their language, with their name in its letters on the card and in the message. Tick guests and move them, or tap a guest's language.",
                    "हर मेहमान को उसकी भाषा में संदेश मिलेगा, और कार्ड व संदेश में नाम उसी लिपि में। मेहमानों पर टिक करके उन्हें दूसरी भाषा में डालें, या किसी मेहमान की भाषा पर टैप करें।",
                    "દરેક મહેમાનને તેમની ભાષામાં સંદેશ મળશે, અને કાર્ડ તથા સંદેશમાં નામ એ જ લિપિમાં. મહેમાનો પર ટિક કરીને બીજી ભાષામાં મૂકો, અથવા કોઈ મહેમાનની ભાષા પર ટૅપ કરો.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Lang.entries.forEach { l ->
                    val on = group == l
                    val empty = counts.getValue(l) > 0 && project.message.of(l).body.isBlank()
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (on) Palette.RoseTint else MaterialTheme.colorScheme.surface)
                            .border(if (on) 2.dp else 1.dp, if (on) Palette.Rose else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            .clickable { group = if (on) null else l }
                            .semantics { this.selected = on }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(counts.getValue(l).toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (on) Palette.RoseDeep else MaterialTheme.colorScheme.onSurface)
                        Text(l.native, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        if (empty) Text(t("No message", "संदेश नहीं", "સંદેશ નથી"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, maxLines = 1)
                    }
                }
            }
        }
        ProjectLogic.languagesWithoutMessage(project).forEach { l ->
            item(key = "empty-${l.code}") {
                Banner(
                    t(
                        "${guestsCount(counts.getValue(l))} get the ${l.english} message, but it's empty. You can write it on the next step.",
                        "${guestsCount(counts.getValue(l))} को ${l.native} संदेश मिलेगा, पर वह खाली है। अगले चरण में उसे लिखें।",
                        "${guestsCount(counts.getValue(l))} ને ${l.native} સંદેશ મળશે, પણ તે ખાલી છે. આગળના પગલામાં તે લખો.",
                    ),
                    tone = Tone.WARNING,
                )
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text(t("Search name or number", "नाम या नंबर खोजें", "નામ કે નંબર શોધો")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val ids = shown.map { it.id }
                val allOn = ids.isNotEmpty() && selected.containsAll(ids)
                FilterChip(
                    selected = allOn,
                    enabled = ids.isNotEmpty(),
                    onClick = { ticked = if (allOn) selected - ids.toSet() else selected + ids },
                    label = { Text(if (query.isBlank() && group == null) t("Select all", "सभी चुनें", "બધા પસંદ કરો") else t("Select these ${ids.size}", "ये ${ids.size} चुनें", "આ ${ids.size} પસંદ કરો")) },
                )
                if (selected.isNotEmpty()) {
                    TextButton(onClick = { ticked = emptySet() }) { Text(t("Clear ${selected.size}", "${selected.size} हटाएँ", "${selected.size} હટાવો")) }
                }
                if (group != null) TextButton(onClick = { group = null }) { Text(t("Show all languages", "सभी भाषाएँ दिखाएँ", "બધી ભાષાઓ બતાવો")) }
            }
        }
        if (selected.isNotEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = Palette.RoseTint) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            t("Move ${guestsCount(selected.size)} to", "${guestsCount(selected.size)} को इसमें डालें", "${guestsCount(selected.size)} ને આમાં મૂકો"),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Lang.entries.forEach { l ->
                                val already = guests.filter { it.id in selected }.all { it.language == l }
                                Button(
                                    onClick = { vm.setGuestLanguage(selected, l); ticked = emptySet() },
                                    enabled = !already,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp),
                                ) { Text(l.native, maxLines = 1) }
                            }
                        }
                    }
                }
            }
        }
        Lang.entries.filter { group == null || group == it }.forEach { l ->
            val inGroup = shown.filter { it.language == l }
            item(key = "head-${l.code}") {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.native, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(guestsCount(counts.getValue(l)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Pill(originLabel(project.message.of(l)), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (inGroup.isEmpty()) {
                item(key = "none-${l.code}") {
                    Text(
                        if (query.isNotBlank()) t("No match here.", "यहाँ कोई नहीं मिला।", "અહીં કોઈ મળ્યું નહીં.")
                        else t("No guests in ${l.english}. Tick guests above and tap ${l.native} to move them here.", "${l.native} में कोई मेहमान नहीं। ऊपर मेहमानों पर टिक करें और उन्हें यहाँ लाने के लिए ${l.native} दबाएँ।", "${l.native} માં કોઈ મહેમાન નથી. ઉપર મહેમાનો પર ટિક કરો અને અહીં લાવવા ${l.native} દબાવો."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(inGroup, key = { it.id }) { g ->
                LanguageRow(
                    g = g,
                    checked = g.id in selected,
                    onToggle = { ticked = if (g.id in selected) selected - g.id else selected + g.id },
                    onMove = { vm.setGuestLanguage(setOf(g.id), it) },
                    onFix = { fixing = g.id },
                )
            }
        }
        item {
            if (guests.isEmpty()) {
                TextButton(onClick = { vm.goTo(Step.GUESTS) }) { Text(t("Add guests first", "पहले मेहमान जोड़ें", "પહેલા મહેમાન ઉમેરો")) }
            }
        }
    }

    fixing?.let { id ->
        guests.firstOrNull { it.id == id }?.let { g -> NameFixDialog(vm, project, g, onDismiss = { fixing = null }) } ?: run { fixing = null }
    }
}

@Composable
private fun LanguageRow(g: Guest, checked: Boolean, onToggle: () -> Unit, onMove: (Lang) -> Unit, onFix: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val shownName = ProjectLogic.nameIn(g, g.language)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (checked) Palette.RoseTint else MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle),
    ) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(shownName.ifBlank { t("(no name)", "(नाम नहीं)", "(નામ નથી)") }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(g.name.takeIf { it != shownName && it.isNotBlank() }, g.phone.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onFix) {
                Icon(Icons.Filled.Edit, t("Fix the spelling of ${g.name}", "${g.name} की स्पेलिंग ठीक करें", "${g.name} નો સ્પેલિંગ સુધારો"), Modifier.size(20.dp))
            }
            Box {
                TextButton(onClick = { menu = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(g.language.native, maxLines = 1)
                    Icon(Icons.Filled.ArrowDropDown, t("Change language", "भाषा बदलें", "ભાષા બદલો"))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    Lang.entries.forEach { l ->
                        DropdownMenuItem(
                            text = { Text(l.label + if (l == g.language) " ✓" else "") },
                            onClick = { menu = false; if (l != g.language) onMove(l) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The guest's name as it goes on their card and in their message, in their language's letters.
 * The host can correct Amantran's spelling; the card below shows it as they type.
 */
@Composable
fun NameFixDialog(vm: AppController, project: Project, guest: Guest, onDismiss: () -> Unit) {
    val lang = guest.language
    val auto = remember(guest) { ProjectLogic.nameIn(guest.copy(nativeNames = guest.nativeNames - lang), lang) }
    var text by remember(guest.id) { mutableStateOf(ProjectLogic.nameIn(guest, lang)) }
    val clean = text.replace(Regex("\\s+"), " ").trim()
    val trial = guest.copy(nativeNames = if (clean.isEmpty()) guest.nativeNames - lang else guest.nativeNames + (lang to clean))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("${guest.name}'s name in ${lang.english}", "${guest.name} का नाम ${lang.native} में", "${guest.name} નું નામ ${lang.native} માં")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    t(
                        "This is how it's written on their card and in their message. Amantran spells names by how they sound, so fix it if it looks wrong.",
                        "कार्ड और संदेश में नाम ऐसे लिखा जाएगा। Amantran नाम आवाज़ के हिसाब से लिखता है, गलत लगे तो ठीक करें।",
                        "કાર્ડ અને સંદેશમાં નામ આમ લખાશે. Amantran નામ અવાજ પ્રમાણે લખે છે, ખોટું લાગે તો સુધારો.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(t("Name in ${lang.native}", "${lang.native} में नाम", "${lang.native} માં નામ")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (clean != auto) {
                    OutlinedButton(onClick = { text = auto }) {
                        Text(t("Use Amantran's spelling: $auto", "Amantran की स्पेलिंग लें: $auto", "Amantran નો સ્પેલિંગ લો: $auto"), maxLines = 2)
                    }
                }
                GuestPreview(vm, project, trial)
            }
        },
        confirmButton = {
            Button(
                // Saving their own spelling unchanged keeps it, even once Amantran has learnt it too.
                onClick = { vm.setGuestName(guest.id, lang, if (clean.isEmpty() || (clean == auto && clean != guest.nativeNames[lang])) null else clean); onDismiss() },
            ) { Text(t("Save", "सहेजें", "સાચવો")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
    )
}
