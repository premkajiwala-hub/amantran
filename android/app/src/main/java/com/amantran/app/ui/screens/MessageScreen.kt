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
import com.amantran.app.logic.Messages
import com.amantran.app.model.LangMessage
import com.amantran.app.model.MessageOrigin
import com.amantran.app.model.guestsCount
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.theme.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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

@Composable
fun MessageScreen(vm: AppController, project: Project) {
    val edits by vm.edits.collectAsStateWithLifecycle()
    val translating by vm.translating.collectAsStateWithLifecycle()
    val errors by vm.translateErrors.collectAsStateWithLifecycle()
    val lang = project.message.language
    val issues = ProjectLogic.tagIssues(project)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            t("Each language has its own message. Every guest gets the one in their language, as the caption of their card.", "हर भाषा का अपना संदेश है। हर मेहमान को उसकी भाषा वाला संदेश कार्ड के कैप्शन में मिलता है।", "દરેક ભાષાનો પોતાનો સંદેશ છે. દરેક મહેમાનને તેમની ભાષાનો સંદેશ કાર્ડના કૅપ્શનમાં મળે છે."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LanguageTabs(project, lang, translating, errors, issues, onPick = vm::showLanguage)
        TabNote(vm, project, lang, lang in translating, errors[lang])

        MessageEditor(vm, project, lang, lang in translating, edits)

        TagWarnings(issues.filter { it.lang == lang })

        val guest = ProjectLogic.previewGuest(project, lang)
        Section(
            title = t("How it looks", "ऐसा दिखेगा", "આવું દેખાશે"),
            subtitle = if (guest.id == "sample") t("An example guest, ${ProjectLogic.nameIn(guest, lang)}", "उदाहरण मेहमान, ${ProjectLogic.nameIn(guest, lang)}", "ઉદાહરણ મહેમાન, ${ProjectLogic.nameIn(guest, lang)}")
            else t("For ${ProjectLogic.nameIn(guest, lang)}", "${ProjectLogic.nameIn(guest, lang)} के लिए", "${ProjectLogic.nameIn(guest, lang)} માટે"),
        ) {
            GuestPreview(vm, project, guest)
        }
    }
}

/** What a language's message is, in a word. */
fun originLabel(m: LangMessage): String = when {
    m.body.isBlank() -> t("Empty", "खाली", "ખાલી")
    m.origin == MessageOrigin.READY_MADE -> t("Ready-made", "तैयार", "તૈયાર")
    m.origin == MessageOrigin.AUTO -> t("Auto", "अपने-आप", "આપમેળે")
    else -> t("Edited", "आपका", "તમારો")
}

/** One tab per language: its name, whether its message is Auto or Edited, and how many guests get it. */
@Composable
private fun LanguageTabs(
    project: Project,
    selected: Lang,
    translating: Set<Lang>,
    errors: Map<Lang, String>,
    issues: List<Messages.TagIssue>,
    onPick: (Lang) -> Unit,
) {
    val counts = ProjectLogic.languageCounts(project)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Lang.entries.forEach { l ->
            val m = project.message.of(l)
            val on = l == selected
            val count = counts.getValue(l)
            val trouble = (count > 0 && m.body.isBlank()) || l in errors || issues.any { it.lang == l } || Messages.isStale(project.message, l)
            Column(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (on) Palette.RoseTint else MaterialTheme.colorScheme.surface)
                    .border(if (on) 2.dp else 1.dp, if (on) Palette.Rose else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    .clickable { onPick(l) }
                    .semantics { this.selected = on }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(l.native, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    if (trouble) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.Warning, t("Needs a look", "देखना ज़रूरी", "જોવું જરૂરી"), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                    }
                }
                if (l in translating) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    val (bg, fg) = when {
                        m.body.isBlank() -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        m.origin == MessageOrigin.EDITED -> Palette.GreenTint to Palette.Green
                        m.origin == MessageOrigin.AUTO -> Palette.BlueTint to Palette.Blue
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Pill(originLabel(m), bg, fg)
                }
                Text(
                    if (count == 0) t("No guests", "कोई मेहमान नहीं", "કોઈ મહેમાન નથી") else guestsCount(count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A line under the tabs about the message showing: where it came from, and what needs doing. */
@Composable
private fun TabNote(vm: AppController, project: Project, lang: Lang, translating: Boolean, error: String?) {
    val m = project.message.of(lang)
    val count = ProjectLogic.languageCounts(project).getValue(lang)
    val sources = Messages.sources(project.message, lang)
    when {
        error != null -> Section(title = t("Couldn't translate", "अनुवाद नहीं हो पाया", "અનુવાદ ન થયો"), subtitle = error) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val from = m.from ?: sources.firstOrNull()
                if (from != null) OutlinedButton(onClick = { vm.translateInto(lang, from) }) { Text(t("Try again", "फिर से कोशिश करें", "ફરી પ્રયત્ન કરો")) }
                if (Messages.isStale(project.message, lang)) TextButton(onClick = { vm.keepTranslation(lang) }) { Text(t("Keep it as it is", "जैसा है वैसा रखें", "જેમ છે તેમ રાખો")) }
            }
        }
        translating -> Unit
        Messages.isStale(project.message, lang) -> Banner(
            t("Your ${m.from!!.english} message changed, so this translation is being updated.", "आपका ${m.from.native} संदेश बदला है, इसलिए यह अनुवाद फिर से बन रहा है।", "તમારો ${m.from.native} સંદેશ બદલાયો છે, એટલે આ અનુવાદ ફરી બને છે."),
            tone = Tone.INFO,
        )
        m.origin == MessageOrigin.AUTO && m.from != null -> Banner(
            t("Translated automatically from your ${m.from.english} message. It's kept up to date with it until you change it here.", "आपके ${m.from.native} संदेश से अपने-आप अनुवाद हुआ। जब तक आप इसे यहाँ नहीं बदलते, यह उसके साथ बदलता रहेगा।", "તમારા ${m.from.native} સંદેશમાંથી આપમેળે અનુવાદ થયો. તમે અહીં ન બદલો ત્યાં સુધી તે તેની સાથે બદલાતો રહેશે."),
            tone = Tone.INFO,
        )
        m.body.isBlank() && count > 0 -> Banner(
            t("${guestsCount(count)} get the ${lang.english} message, but it's empty. Write one, or translate it from another language below.", "${guestsCount(count)} को ${lang.native} संदेश मिलेगा, पर वह खाली है। संदेश लिखें, या नीचे दूसरी भाषा से अनुवाद करें।", "${guestsCount(count)} ને ${lang.native} સંદેશ મળશે, પણ તે ખાલી છે. સંદેશ લખો, અથવા નીચે બીજી ભાષામાંથી અનુવાદ કરો."),
            tone = Tone.WARNING,
        )
        m.origin == MessageOrigin.READY_MADE && sources.isNotEmpty() -> Banner(
            t("This is Amantran's ready-made ${lang.english} message. To send your own ${sources.first().english} message here instead, tap \"${sources.first().native}\" under Translate from.", "यह Amantran का तैयार ${lang.native} संदेश है। इसकी जगह अपना ${sources.first().native} संदेश भेजने के लिए नीचे \"इससे अनुवाद\" में \"${sources.first().native}\" दबाएँ।", "આ Amantran નો તૈયાર ${lang.native} સંદેશ છે. તેના બદલે તમારો ${sources.first().native} સંદેશ મોકલવા નીચે \"આમાંથી અનુવાદ\" માં \"${sources.first().native}\" દબાવો."),
            tone = Tone.TIP,
        )
        else -> Unit
    }
    if (count == 0) {
        Text(
            t("No guests get the ${lang.english} message yet. Guests are put into languages on the Languages step.", "अभी किसी मेहमान को ${lang.native} संदेश नहीं मिलेगा। भाषा चरण में मेहमानों की भाषा चुनी जाती है।", "હજી કોઈ મહેમાનને ${lang.native} સંદેશ નહીં મળે. ભાષા પગલામાં મહેમાનોની ભાષા પસંદ થાય છે."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Missing, broken or unknown tags in one language's message. */
@Composable
private fun TagWarnings(issues: List<Messages.TagIssue>) {
    if (issues.isEmpty()) return
    Section(title = t("Check the tags", "टैग जाँचें", "ટૅગ તપાસો")) {
        issues.forEach { i ->
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    when (i.problem) {
                        Messages.TagProblem.MISSING -> t("{${i.tag}} is missing here. Your ${i.usedIn!!.english} message has it.", "{${i.tag}} यहाँ नहीं है। आपके ${i.usedIn!!.native} संदेश में है।", "{${i.tag}} અહીં નથી. તમારા ${i.usedIn!!.native} સંદેશમાં છે.")
                        Messages.TagProblem.BROKEN -> t("\"${i.tag}\" looks like a broken tag. Tags are written in small English letters inside { }, like {name}.", "\"${i.tag}\" टूटा हुआ टैग लगता है। टैग { } के अंदर छोटे अंग्रेज़ी अक्षरों में लिखे जाते हैं, जैसे {name}।", "\"${i.tag}\" તૂટેલો ટૅગ લાગે છે. ટૅગ { } ની અંદર નાના અંગ્રેજી અક્ષરોમાં લખાય છે, જેમ કે {name}.")
                        Messages.TagProblem.UNKNOWN -> t("{${i.tag}} isn't one of your tags, so it would be left out. Check the spelling, or add it with Your own.", "{${i.tag}} आपका कोई टैग नहीं है, इसलिए छूट जाएगा। स्पेलिंग जाँचें, या \"अपना\" से जोड़ें।", "{${i.tag}} તમારો કોઈ ટૅગ નથી, એટલે છૂટી જશે. સ્પેલિંગ તપાસો, અથવા \"પોતાનું\" થી ઉમેરો.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageEditor(vm: AppController, project: Project, lang: Lang, translating: Boolean, edits: Int) {
    // The words in the box: put in again for each language, and whenever they change from outside
    // it (Clear, Undo, a translation). The box itself stays. Swapping in a new box made the "How it
    // looks" preview below miss that change, so it kept showing the old message.
    val box = remember(edits, lang) { mutableStateOf(TextFieldValue(project.message.of(lang).body)) }
    val field = box.value
    // Picking a date: true when the {date} tag should also go into the message afterwards.
    var pickingDate by remember { mutableStateOf<Boolean?>(null) }
    var addingOwn by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }

    fun push(v: TextFieldValue) {
        val typed = v.text != box.value.text
        box.value = v
        // Only a change of words is the host's edit; moving the cursor or a selection isn't. (A
        // text box also reports its words once more when it loses focus.)
        if (typed) vm.editMessage(lang, v.text)
    }

    fun insertTag(key: String) {
        val token = "{$key}"
        val now = box.value
        val sel = now.selection
        push(TextFieldValue(now.text.replaceRange(sel.min, sel.max, token), TextRange(sel.min + token.length)))
    }

    val ownKeys = project.tagValues.keys.filter { it != "name" && it != "date" }
    val sources = Messages.sources(project.message, lang)

    Section(
        title = t("${lang.native} message", "${lang.native} संदेश", "${lang.native} સંદેશ"),
        subtitle = t("Words in {curly brackets} are tags: each one is filled in for every guest.", "{कोष्ठक} वाले शब्द टैग हैं: हर मेहमान के लिए भर जाते हैं।", "{કૌંસ} વાળા શબ્દો ટૅગ છે: દરેક મહેમાન માટે ભરાઈ જાય છે."),
    ) {
        if (sources.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Translate from", "इससे अनुवाद", "આમાંથી અનુવાદ"), style = MaterialTheme.typography.labelLarge)
                sources.forEach { from ->
                    AssistChip(
                        onClick = { vm.translateInto(lang, from) },
                        enabled = !translating,
                        label = { Text(from.native) },
                        leadingIcon = { Icon(Icons.Filled.Refresh, null, Modifier.size(16.dp)) },
                    )
                }
            }
        }
        FormattedMessageField(
            value = field,
            onChange = { push(it) },
            onClear = { vm.clearMessage(lang) },
            busy = if (translating) {
                t("Translating into ${lang.native}… The first time, the language downloads (about 30 MB).", "${lang.native} में अनुवाद हो रहा है… पहली बार भाषा डाउनलोड होती है (लगभग 30 MB)।", "${lang.native} માં અનુવાદ થાય છે… પહેલી વાર ભાષા ડાઉનલોડ થાય છે (આશરે 30 MB).")
            } else null,
        )
        Text(t("Insert a tag where the cursor is", "कर्सर की जगह टैग डालें", "કર્સરની જગ્યાએ ટૅગ ઉમેરો"), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = { insertTag("name") }, enabled = !translating, label = { Text(t("Guest's name", "मेहमान का नाम", "મહેમાનનું નામ")) })
            AssistChip(
                onClick = { if (ProjectLogic.cleanDate(project.tagValues["date"]) != null) insertTag("date") else pickingDate = true },
                enabled = !translating,
                label = { Text(t("Date", "तारीख", "તારીખ")) },
                leadingIcon = { Icon(Icons.Filled.DateRange, null, Modifier.size(16.dp)) },
            )
            ownKeys.forEach { k -> AssistChip(onClick = { insertTag(k) }, enabled = !translating, label = { Text(ownLabel(k)) }) }
            AssistChip(onClick = { addingOwn = true }, enabled = !translating, label = { Text(t("Your own", "अपना", "પોતાનું")) }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
        }
        if (project.message.of(lang).origin != MessageOrigin.READY_MADE) {
            TextButton(onClick = { vm.useReadyMade(lang) }, enabled = !translating) {
                Text(t("Use the ready-made ${lang.english} message", "तैयार ${lang.native} संदेश लें", "તૈયાર ${lang.native} સંદેશ લો"))
            }
        }
    }

    TagValuesSection(project, lang, field.text, onEdit = { key -> if (key == "date") pickingDate = false else editing = key })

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
private fun TagValuesSection(project: Project, lang: Lang, body: String, onEdit: (String) -> Unit) {
    val tags = Templates.tagsIn(body).filter { it != "name" }
    if (tags.isEmpty()) return
    val missing = tags.filter { project.tagValues[it].orEmpty().isBlank() }.toSet()
    Section(title = t("Your details", "आपकी जानकारी", "તમારી વિગતો"), subtitle = t("The same for every guest. Tap one to change it.", "हर मेहमान के लिए एक जैसी। बदलने के लिए टैप करें।", "દરેક મહેમાન માટે સરખી. બદલવા ટૅપ કરો.")) {
        tags.forEachIndexed { i, key ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val value = project.tagValues[key].orEmpty()
            val shows = when {
                key in missing -> if (key == "date") t("No date yet — tap to pick one", "अभी तारीख नहीं — चुनने के लिए टैप करें", "હજી તારીખ નથી — પસંદ કરવા ટૅપ કરો") else t("No value yet — tap to fill in", "अभी मान नहीं — भरने के लिए टैप करें", "હજી કિંમત નથી — ભરવા ટૅપ કરો")
                key == "date" -> ProjectLogic.cleanDate(value)?.let { ProjectLogic.formatDate(it, lang) } ?: value
                else -> ProjectLogic.tagValuesIn(project, lang)[key] ?: value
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
    val bitmap by produceState<Bitmap?>(null, guest, ProjectLogic.nameIn(guest, guest.language), project.slots, project.card?.revision) {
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
