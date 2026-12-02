package com.amantran.app.ui.screens

import com.amantran.app.model.t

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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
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
import com.amantran.app.logic.MessageVersions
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageScreen(vm: AppController, project: Project) {
    val edits by vm.edits.collectAsStateWithLifecycle()
    var translateTo by remember { mutableStateOf<Lang?>(null) }
    var askAbout by remember { mutableStateOf<Lang?>(null) }
    val sampleGuest = project.guests.firstOrNull() ?: ProjectLogic.sampleGuest(project)

    fun loadTemplate(lang: Lang) = vm.useReadyMade(lang)

    /** Shows the message in [lang] as it's stored, or offers to translate it. */
    fun go(lang: Lang) {
        if (!vm.showStoredLanguage(lang)) translateTo = lang
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Section(title = t("Language", "भाषा", "ભાષા"), subtitle = t("Sent with every card as the photo's caption.", "हर कार्ड के साथ फ़ोटो के कैप्शन के रूप में जाता है।", "દરેક કાર્ડ સાથે ફોટાના કૅપ્શન તરીકે જાય છે.")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Lang.entries.forEach { lang ->
                    FilterChip(
                        selected = project.message.language == lang,
                        onClick = {
                            if (lang == project.message.language) return@FilterChip
                            // A ready-made message is swapped for that language's; the host's own is
                            // shown as written (its own language) or as translated before, else translated.
                            if (!project.message.edited) loadTemplate(lang) else when (MessageVersions.change(project.message)) {
                                // Written over a translation: it's the message now, so nothing
                                // translated from the old one may show again.
                                MessageVersions.Change.NEW_MESSAGE -> { vm.settleMessage(newMessage = true); go(lang) }
                                MessageVersions.Change.UNCLEAR -> askAbout = lang
                                else -> go(lang)
                            }
                        },
                        label = { Text(lang.native) },
                    )
                }
            }
            val m = project.message
            if (m.edited && m.original != null) {
                Text(
                    if (m.language == m.originalLanguage || MessageVersions.change(m) == MessageVersions.Change.NEW_MESSAGE) t("This is your message as you wrote it. Other languages are translated from it.", "यह आपका संदेश है, जैसा आपने लिखा। दूसरी भाषाएँ इसी से अनुवाद होती हैं।", "આ તમારો સંદેશ છે, જેમ તમે લખ્યો. બીજી ભાષાઓ તેમાંથી અનુવાદ થાય છે.")
                    else t("Translated from your ${m.originalLanguage.english} message. Tap ${m.originalLanguage.native} to see it exactly as you wrote it.", "आपके ${m.originalLanguage.native} संदेश से अनुवाद। जैसा आपने लिखा वैसा देखने के लिए ${m.originalLanguage.native} दबाएँ।", "તમારા ${m.originalLanguage.native} સંદેશમાંથી અનુવાદ. જેમ લખ્યો તેમ જોવા ${m.originalLanguage.native} દબાવો."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Not by language: typing in another script changes it, and the box must keep its cursor.
        key(edits) {
            MessageEditor(vm, project, sampleGuest)
        }

        Section(
            title = t("How it looks", "ऐसा दिखेगा", "આવું દેખાશે"),
            subtitle = if (project.guests.isEmpty()) t("An example guest, ${sampleGuest.name}", "उदाहरण मेहमान, ${sampleGuest.name}", "ઉદાહરણ મહેમાન, ${sampleGuest.name}") else t("For ${sampleGuest.name}", "${sampleGuest.name} के लिए", "${sampleGuest.name} માટે"),
        ) {
            GuestPreview(vm, project, sampleGuest)
        }
    }

    askAbout?.let { lang ->
        ChangedTranslationDialog(
            shown = project.message.language,
            original = project.message.originalLanguage,
            onNew = { askAbout = null; vm.settleMessage(newMessage = true); go(lang) },
            onCorrection = { askAbout = null; vm.settleMessage(newMessage = false); go(lang) },
            onDismiss = { askAbout = null },
        )
    }

    translateTo?.let { lang ->
        AlertDialog(
            onDismissRequest = { translateTo = null },
            title = { Text(t("Switch to ${lang.native}?", "${lang.native} पर जाएँ?", "${lang.native} પર જવું?")) },
            text = {
                Text(t("Translate your message into ${lang.english} (your original stays exactly as you wrote it), or start from the ready-made ${lang.english} message. Guests' names are written in ${lang.native} too.", "अपने संदेश का ${lang.native} में अनुवाद करें (आपका मूल संदेश वैसा ही रहेगा), या तैयार ${lang.native} संदेश से शुरू करें। मेहमानों के नाम भी ${lang.native} में लिखे जाएँगे।", "તમારા સંદેશનો ${lang.native} માં અનુવાદ કરો (તમારો મૂળ સંદેશ એમ જ રહેશે), અથવા તૈયાર ${lang.native} સંદેશથી શરૂ કરો. મહેમાનોનાં નામ પણ ${lang.native} માં લખાશે."))
            },
            confirmButton = { TextButton(onClick = { translateTo = null; vm.translateMessage(lang) }) { Text(t("Translate mine", "मेरा अनुवाद करें", "મારો અનુવાદ કરો")) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { translateTo = null }) { Text(t("Cancel", "रद्द करें", "રદ કરો")) }
                    TextButton(onClick = {
                        translateTo = null
                        loadTemplate(lang)
                    }) { Text(t("Ready-made", "तैयार वाला", "તૈયાર")) }
                }
            },
        )
    }
}

/** Asked when the host changed a translation so much that it may be a new message. */
@Composable
fun ChangedTranslationDialog(shown: Lang, original: Lang, onNew: () -> Unit, onCorrection: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Is this a new message?", "क्या यह नया संदेश है?", "શું આ નવો સંદેશ છે?")) },
        text = {
            Text(t("You changed the ${shown.english} text. If it's a new message, the other languages will be translated from it. If you were correcting the translation, your ${original.english} message stays as it is.", "आपने ${shown.native} संदेश बदला है। अगर यह नया संदेश है, तो दूसरी भाषाएँ इसी से अनुवाद होंगी। अगर आप अनुवाद सुधार रहे थे, तो आपका ${original.native} संदेश वैसा ही रहेगा।", "તમે ${shown.native} સંદેશ બદલ્યો છે. જો આ નવો સંદેશ છે, તો બીજી ભાષાઓ તેમાંથી અનુવાદ થશે. જો તમે અનુવાદ સુધારતા હતા, તો તમારો ${original.native} સંદેશ એમ જ રહેશે."))
        },
        confirmButton = { TextButton(onClick = onNew) { Text(t("New message", "नया संदेश", "નવો સંદેશ")) } },
        dismissButton = { TextButton(onClick = onCorrection) { Text(t("Just a correction", "सिर्फ़ सुधार", "ફક્ત સુધારો")) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageEditor(vm: AppController, project: Project, sampleGuest: Guest) {
    var field by remember { mutableStateOf(TextFieldValue(project.message.body)) }
    // Picking a date: true when the {date} tag should also go into the message afterwards.
    var pickingDate by remember { mutableStateOf<Boolean?>(null) }
    var addingOwn by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }

    fun push(v: TextFieldValue) {
        field = v
        vm.editMessage(v.text)
    }

    fun insertTag(key: String) {
        val token = "{$key}"
        val sel = field.selection
        push(TextFieldValue(field.text.replaceRange(sel.min, sel.max, token), TextRange(sel.min + token.length)))
    }

    val ownKeys = project.tagValues.keys.filter { it != "name" && it != "date" }

    Section(title = t("Message", "संदेश", "સંદેશ"), subtitle = t("Words in {curly brackets} are tags: each one is filled in for every guest.", "{कोष्ठक} वाले शब्द टैग हैं: हर मेहमान के लिए भर जाते हैं।", "{કૌંસ} વાળા શબ્દો ટૅગ છે: દરેક મહેમાન માટે ભરાઈ જાય છે.")) {
        FormattedMessageField(
            value = field,
            onChange = ::push,
        )
        Text(t("Insert a tag where the cursor is", "कर्सर की जगह टैग डालें", "કર્સરની જગ્યાએ ટૅગ ઉમેરો"), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = { insertTag("name") }, label = { Text(t("Guest's name", "मेहमान का नाम", "મહેમાનનું નામ")) })
            AssistChip(
                onClick = { if (ProjectLogic.cleanDate(project.tagValues["date"]) != null) insertTag("date") else pickingDate = true },
                label = { Text(t("Date", "तारीख", "તારીખ")) },
                leadingIcon = { Icon(Icons.Filled.DateRange, null, Modifier.size(16.dp)) },
            )
            ownKeys.forEach { k -> AssistChip(onClick = { insertTag(k) }, label = { Text(ownLabel(k)) }) }
            AssistChip(onClick = { addingOwn = true }, label = { Text(t("Your own", "अपना", "પોતાનું")) }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
        }
        TextButton(onClick = {
            vm.useReadyMade(project.message.language)
        }) { Text(t("Reset to the ready-made message", "तैयार संदेश पर लौटें", "તૈયાર સંદેશ પર પાછા જાઓ")) }
    }

    TagValuesSection(project, field.text, onEdit = { key -> if (key == "date") pickingDate = false else editing = key })

    pickingDate?.let { insertAfter ->
        DateTagPicker(
            current = project.tagValues["date"],
            onPick = { iso ->
                vm.setTagValue("date", iso)
                if (insertAfter) insertTag("date")
                pickingDate = null
            },
            onDismiss = { pickingDate = null },
        )
    }
    editing?.let { key ->
        ValueDialog(
            label = ownLabel(key),
            initial = project.tagValues[key].orEmpty(),
            onSave = { vm.setTagValue(key, it); editing = null },
            onDismiss = { editing = null },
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

/** "{dress_code}" shown as "Dress code". */
private fun ownLabel(key: String): String = key.replace('_', ' ').replaceFirstChar { it.uppercase() }

/** Every tag used in the message, with what it will say; tap one to change its value. */
@Composable
private fun TagValuesSection(project: Project, body: String, onEdit: (String) -> Unit) {
    val tags = Templates.tagsIn(body).filter { it != "name" }
    if (tags.isEmpty()) return
    val missing = ProjectLogic.tagsMissingValues(project, body).toSet()
    val lang = project.message.language
    Section(title = t("Your details", "आपकी जानकारी", "તમારી વિગતો"), subtitle = t("The same for every guest. Tap one to change it.", "हर मेहमान के लिए एक जैसी। बदलने के लिए टैप करें।", "દરેક મહેમાન માટે સરખી. બદલવા ટૅપ કરો.")) {
        tags.forEachIndexed { i, key ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val value = project.tagValues[key].orEmpty()
            val shows = when {
                key in missing -> if (key == "date") t("No date yet — tap to pick one", "अभी तारीख नहीं — चुनने के लिए टैप करें", "હજી તારીખ નથી — પસંદ કરવા ટૅપ કરો") else t("No value yet — tap to fill in", "अभी मान नहीं — भरने के लिए टैप करें", "હજી કિંમત નથી — ભરવા ટૅપ કરો")
                key == "date" -> ProjectLogic.cleanDate(value)?.let { ProjectLogic.formatDate(it, lang) } ?: value
                else -> value
            }
            Row(Modifier.fillMaxWidth().clickable { onEdit(key) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when {
                        key in missing -> Icons.Filled.Warning
                        key == "date" -> Icons.Filled.DateRange
                        else -> Icons.Filled.Edit
                    },
                    null,
                    tint = if (key in missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (key == "date") t("Date", "तारीख", "તારીખ") else ownLabel(key), fontWeight = FontWeight.Medium)
                    Text(shows, style = MaterialTheme.typography.bodySmall, color = if (key in missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A calendar for the {date} tag; the date is written in the message's language for each guest. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTagPicker(current: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val initial = ProjectLogic.cleanDate(current)?.let { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        ?: LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) } },
            ) { Text(t("OK", "ठीक है", "બરાબર")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun ValueDialog(label: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(t("What it says", "इसमें क्या लिखा है", "આમાં શું લખ્યું છે")) }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onSave(value.trim()) }) { Text(t("Save", "सहेजें", "સાચવો")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
    )
}

@Composable
private fun OwnTagDialog(onAdd: (String, String) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Add your own detail", "अपनी जानकारी जोड़ें", "પોતાની વિગત ઉમેરો")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Anything else for the message, like the venue or a dress code. It's the same for every guest, and you can use it as many times as you like.", "संदेश के लिए कुछ और, जैसे स्थान या ड्रेस कोड। यह हर मेहमान के लिए एक जैसा है, और आप इसे जितनी बार चाहें उपयोग कर सकते हैं।", "સંદેશ માટે બીજું કંઈ, જેમ કે સ્થળ કે ડ્રેસ કોડ. તે દરેક મહેમાન માટે સરખું છે, અને તમે તેને જેટલી વાર ઇચ્છો વાપરી શકો."))
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text(t("What it is", "यह क्या है", "આ શું છે")) }, placeholder = { Text(t("Venue", "स्थान", "સ્થળ")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(t("What it says", "इसमें क्या लिखा है", "આમાં શું લખ્યું છે")) }, placeholder = { Text("Shubh Banquet, Surat") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = label.isNotBlank() && value.isNotBlank() && Templates.keyFor(label) !in setOf("name", "date"), onClick = { onAdd(label, value.trim()) }) { Text(t("Insert", "डालें", "ઉમેરો")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
    )
}

/** A guest's card and message, as they'll receive them. */
@Composable
fun GuestPreview(vm: AppController, project: Project, guest: Guest) {
    val bitmap by produceState<Bitmap?>(null, guest, project.slots, project.card?.revision) {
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
