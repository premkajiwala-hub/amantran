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
        Section(title = t("Language", "भाषा", "ભાષા"), subtitle = t("Sent with every card as the photo's caption.", "हर कार्ड के साथ फ़ोटो के कैप्शन के रूप में जाता है।", "દરેક કાર્ડ સાથે ફોટાના કૅપ્શન તરીકે જાય છે.")) {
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
            Text(t("Ready-made messages", "तैयार संदेश", "તૈયાર સંદેશ"), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (project.message.edited) switchTo = project.message.language to false else loadTemplate(project.message.language, false) }) {
                    Text(t("Detailed", "विस्तार से", "વિગતવાર"))
                }
                OutlinedButton(onClick = { if (project.message.edited) switchTo = project.message.language to true else loadTemplate(project.message.language, true) }) {
                    Text(t("Simple (name only)", "सरल (सिर्फ़ नाम)", "સાદો (ફક્ત નામ)"))
                }
            }
            if (missingNames > 0) {
                val lang = project.message.language
                Banner(t("$missingNames guest names are still in English letters, so they'd show in English inside this ${lang.english} message.", "$missingNames मेहमानों के नाम अभी अंग्रेज़ी अक्षरों में हैं, इसलिए इस ${lang.native} संदेश में अंग्रेज़ी में दिखेंगे।", "$missingNames મહેમાનોનાં નામ હજી અંગ્રેજી અક્ષરોમાં છે, એટલે આ ${lang.native} સંદેશમાં અંગ્રેજીમાં દેખાશે."), tone = Tone.WARNING)
                Button(onClick = { vm.convertNames(lang, onlyMissing = true) }) { Text(t("Write names in ${lang.native}", "नाम ${lang.native} में लिखें", "નામ ${lang.native} માં લખો")) }
                Text(t("Free, on this phone. Check the names afterwards on the Names step.", "मुफ़्त, इसी फ़ोन पर। बाद में नाम चरण में नाम जाँच लें।", "મફત, આ જ ફોન પર. પછી નામ પગલામાં નામ તપાસી લો."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        key(edits, project.message.language) {
            MessageEditor(vm, project, sampleGuest)
        }

        Section(
            title = t("How it looks", "ऐसा दिखेगा", "આવું દેખાશે"),
            subtitle = if (project.guests.isEmpty()) t("An example guest, ${sampleGuest.name}", "उदाहरण मेहमान, ${sampleGuest.name}", "ઉદાહરણ મહેમાન, ${sampleGuest.name}") else t("For ${sampleGuest.name}", "${sampleGuest.name} के लिए", "${sampleGuest.name} માટે"),
        ) {
            GuestPreview(vm, project, sampleGuest)
        }
    }

    switchTo?.let { (lang, simple) ->
        ConfirmDialog(
            title = t("Replace your message?", "आपका संदेश बदलें?", "તમારો સંદેશ બદલવો?"),
            text = t("This replaces the message you wrote with the ready-made ${if (simple) "simple" else "detailed"} ${lang.english} one.", "यह आपके लिखे संदेश को तैयार ${if (simple) "सरल" else "विस्तृत"} ${lang.native} संदेश से बदल देगा।", "આ તમારા લખેલા સંદેશને તૈયાર ${if (simple) "સાદા" else "વિગતવાર"} ${lang.native} સંદેશથી બદલી દેશે."),
            confirmLabel = t("Replace", "बदलें", "બદલો"),
            onConfirm = { loadTemplate(lang, simple) },
            onDismiss = { switchTo = null },
            dismissLabel = t("Keep mine", "मेरा रखें", "મારો રાખો"),
        )
    }

    translateTo?.let { lang ->
        AlertDialog(
            onDismissRequest = { translateTo = null },
            title = { Text(t("Switch to ${lang.native}?", "${lang.native} पर जाएँ?", "${lang.native} પર જવું?")) },
            text = {
                Text(t("Translate the message you wrote into ${lang.english}, or start from the ready-made ${lang.english} message. Guests' names are written in ${lang.native} too.", "अपने लिखे संदेश का ${lang.native} में अनुवाद करें, या तैयार ${lang.native} संदेश से शुरू करें। मेहमानों के नाम भी ${lang.native} में लिखे जाएँगे।", "તમારા લખેલા સંદેશનો ${lang.native} માં અનુવાદ કરો, અથવા તૈયાર ${lang.native} સંદેશથી શરૂ કરો. મહેમાનોનાં નામ પણ ${lang.native} માં લખાશે."))
            },
            confirmButton = { TextButton(onClick = { translateTo = null; vm.translateMessage(lang) }) { Text(t("Translate mine", "मेरा अनुवाद करें", "મારો અનુવાદ કરો")) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { translateTo = null }) { Text(t("Cancel", "रद्द करें", "રદ કરો")) }
                    TextButton(onClick = {
                        translateTo = null
                        loadTemplate(lang, simple = false)
                        if (ProjectLogic.namesMissingScript(project, lang).isNotEmpty()) vm.convertNames(lang, onlyMissing = true)
                    }) { Text(t("Ready-made", "तैयार वाला", "તૈયાર")) }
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

    Section(title = t("Message", "संदेश", "સંદેશ"), subtitle = t("Words in {curly brackets} are tags: each one is replaced for every guest. Tap a tag below to see what it does.", "{मोटे कोष्ठक} वाले शब्द टैग हैं: हर मेहमान के लिए बदल जाते हैं। नीचे किसी टैग पर टैप करके देखें वह क्या करता है।", "{કૌંસ} વાળા શબ્દો ટૅગ છે: દરેક મહેમાન માટે બદલાય છે. નીચે કોઈ ટૅગ પર ટૅપ કરીને જુઓ તે શું કરે છે.")) {
        FormattedMessageField(
            value = field,
            onChange = ::push,
        )
        Text(t("Insert a tag", "टैग डालें", "ટૅગ ઉમેરો"), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Templates.PLACEHOLDERS.forEach { ph ->
                // A tag already in the message only needs its value; tapping it doesn't add a copy.
                AssistChip(onClick = { request = TagRequest(ph.key, insert = ph.key !in Templates.tagsIn(field.text)) }, label = { Text(ph.label) })
            }
            project.tagValues.keys.filter { Templates.placeholder(it) == null }.forEach { k ->
                AssistChip(onClick = { request = TagRequest(k, insert = k !in Templates.tagsIn(field.text)) }, label = { Text("{$k}") })
            }
            AssistChip(onClick = { addingOwn = true }, label = { Text(t("Your own", "अपना", "પોતાનું")) }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
        }
        TextButton(onClick = {
            val lang = project.message.language
            vm.update { p -> p.copy(message = p.message.copy(body = Templates.DEFAULTS.getValue(lang), edited = false)) }
            vm.bumpEdits()
        }) { Text(t("Reset to the ready-made message", "तैयार संदेश पर लौटें", "તૈયાર સંદેશ પર પાછા જાઓ")) }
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
    Section(title = t("Tags in your message", "आपके संदेश के टैग", "તમારા સંદેશના ટૅગ"), subtitle = t("Tap one to change its value.", "मान बदलने के लिए किसी पर टैप करें।", "કિંમત બદલવા કોઈ પર ટૅપ કરો.")) {
        tags.forEachIndexed { i, key ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val ph = Templates.placeholder(key)
            val value = project.tagValues[key].orEmpty()
            val shows = when {
                key in missing -> t("No value yet — tap to fill in", "अभी मान नहीं — भरने के लिए टैप करें", "હજી કિંમત નથી — ભરવા ટૅપ કરો")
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
                    Text("{$key}  ${ph?.label ?: t("Your own", "अपना", "પોતાનું")}", fontWeight = FontWeight.Medium)
                    Text(shows, style = MaterialTheme.typography.bodySmall, color = if (key in missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun autoSummary(key: String, project: Project): String = when (key) {
    "name" -> t("Each guest's own name", "हर मेहमान का अपना नाम", "દરેક મહેમાનનું પોતાનું નામ")
    "functions" -> t("Each guest's own functions", "हर मेहमान के अपने समारोह", "દરેક મહેમાનના પોતાના પ્રસંગો")
    "date" -> t("Date of each guest's first function", "हर मेहमान के पहले समारोह की तारीख", "દરેક મહેમાનના પહેલા પ્રસંગની તારીખ")
    "venue" -> t("Place of each guest's first function", "हर मेहमान के पहले समारोह का स्थान", "દરેક મહેમાનના પહેલા પ્રસંગનું સ્થળ")
    "persons" -> t("From each guest's group", "हर मेहमान के समूह से", "દરેક મહેમાનના જૂથમાંથી")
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
                Text(ph?.description ?: t("Your own detail. Type it once; every message uses it.", "आपकी अपनी जानकारी। एक बार लिखें; हर संदेश में आएगी।", "તમારી પોતાની વિગત. એક વાર લખો; દરેક સંદેશમાં આવશે."))
                if (needsValue) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(ph?.label ?: t("Value", "मान", "કિંમત")) },
                        placeholder = { Text(ph?.example ?: "") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(t("Example", "उदाहरण", "ઉદાહરણ"), style = MaterialTheme.typography.labelLarge)
                Text(t("In your message:  $sentence", "आपके संदेश में:  $sentence", "તમારા સંદેશમાં:  $sentence"), style = MaterialTheme.typography.bodyMedium)
                MessageBubble(sentence.replace("{$key}", shown.ifBlank { "…" }))
                if (needsValue && value.isBlank()) {
                    Text(t("Without a value, this tag is left out of the message.", "मान के बिना यह टैग संदेश से हट जाएगा।", "કિંમત વિના આ ટૅગ સંદેશમાંથી નીકળી જશે."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(if (needsValue) value.trim() else null) }) { Text(if (insert) t("Insert", "डालें", "ઉમેરો") else t("Save", "सहेजें", "સાચવો")) }
        },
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
                Text(t("For anything else you want in the message, like a dress code or a contact number. It's the same for every guest.", "संदेश में कुछ और चाहिए, जैसे ड्रेस कोड या संपर्क नंबर। यह हर मेहमान के लिए एक जैसा है।", "સંદેશમાં બીજું કંઈ જોઈએ, જેમ કે ડ્રેસ કોડ કે સંપર્ક નંબર. તે દરેક મહેમાન માટે સરખું છે."))
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text(t("What it is", "यह क्या है", "આ શું છે")) }, placeholder = { Text(t("Dress code", "ड्रेस कोड", "ડ્રેસ કોડ")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(t("What it says", "इसमें क्या लिखा है", "આમાં શું લખ્યું છે")) }, placeholder = { Text(t("Traditional", "पारंपरिक", "પરંપરાગત")) }, modifier = Modifier.fillMaxWidth())
                if (label.isNotBlank()) {
                    Text(t("It will appear in your message as {${Templates.keyFor(label)}}.", "यह आपके संदेश में {${Templates.keyFor(label)}} के रूप में आएगा।", "તે તમારા સંદેશમાં {${Templates.keyFor(label)}} તરીકે આવશે."), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(enabled = label.isNotBlank() && value.isNotBlank(), onClick = { onAdd(label, value.trim()) }) { Text(t("Insert", "डालें", "ઉમેરો")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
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
