package com.amantran.app.ui.screens

import com.amantran.app.model.t

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.Templates
import com.amantran.app.model.EventFunction
import com.amantran.app.model.Lang
import com.amantran.app.model.MessageSettings
import com.amantran.app.model.Project
import com.amantran.app.ui.AppController
import com.amantran.app.ui.Overlay
import com.amantran.app.ui.PdfChoice
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.ConfirmDialog
import com.amantran.app.ui.components.Section
import com.amantran.app.ui.components.Tone
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun CardScreen(vm: AppController, project: Project) {
    val preview by vm.preview.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickCard(uri)
    }
    val choose = { picker.launch(arrayOf("image/*", "application/pdf")) }
    val card = project.card
    val bmp = preview

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (card == null || bmp == null) {
            Section(
                title = t("Choose your card", "अपना कार्ड चुनें", "તમારું કાર્ડ પસંદ કરો"),
                subtitle = t("A photo or PDF of your invitation card. Amantran writes each guest's name on a copy; your card itself isn't changed.", "आपके निमंत्रण कार्ड की फ़ोटो या PDF। Amantran हर मेहमान का नाम एक कॉपी पर लिखता है; आपका कार्ड नहीं बदलता।", "તમારા આમંત્રણ કાર્ડનો ફોટો કે PDF. Amantran દરેક મહેમાનનું નામ એક નકલ પર લખે છે; તમારું કાર્ડ બદલાતું નથી."),
            ) {
                Button(onClick = choose, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Choose photo or PDF", "फ़ोटो या PDF चुनें", "ફોટો કે PDF પસંદ કરો"))
                }
                Text(
                    t("Use the card with the name space left empty. Next, you'll drag a sample name onto that space once, and every guest's name goes there.", "ऐसा कार्ड लें जिसमें नाम की जगह खाली हो। फिर एक नमूना नाम उस जगह पर एक बार खींचें; हर मेहमान का नाम वहीं आएगा।", "નામની જગ્યા ખાલી હોય તેવું કાર્ડ લો. પછી નમૂનાનું નામ તે જગ્યા પર એક વાર ખેંચો; દરેક મહેમાનનું નામ ત્યાં જ આવશે."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val sample = ProjectLogic.longestName(project) ?: AppController.SAMPLE_NAME
            Section(title = t("Your card", "आपका कार्ड", "તમારું કાર્ડ"), subtitle = card.fileName) {
                SlotCanvas(preview = bmp, slots = project.slots, texts = vm.texts(project, null, sample), modifier = Modifier.clickable { vm.openOverlay(Overlay.PLACE_NAME) })
                if (project.namePlaced) {
                    Banner(t("Name placed. Every guest's name goes in this spot.", "नाम की जगह तय। हर मेहमान का नाम यहीं आएगा।", "નામની જગ્યા નક્કી. દરેક મહેમાનનું નામ અહીં જ આવશે."), tone = Tone.GOOD)
                } else {
                    Banner(t("Next: show Amantran where the guest's name goes.", "अब बताएँ कि मेहमान का नाम कहाँ आएगा।", "હવે બતાવો કે મહેમાનનું નામ ક્યાં આવશે."), tone = Tone.WARNING)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { vm.openOverlay(Overlay.PLACE_NAME) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Edit, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (project.namePlaced) t("Move name", "नाम खिसकाएँ", "નામ ખસેડો") else t("Place name", "नाम रखें", "નામ મૂકો"))
                    }
                    OutlinedButton(onClick = choose, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("Change card", "कार्ड बदलें", "કાર્ડ બદલો"))
                    }
                }
                if (vm.settings.serverConfigured) {
                    OutlinedButton(onClick = vm::readCardWithAi, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Star, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("Read details with AI", "AI से विवरण पढ़ें", "AI થી વિગતો વાંચો"))
                    }
                }
            }

            Text(
                t("Next, add your guests. Functions, dates and groups are on the Functions & groups step; the couple's names and other details go in the message.", "अब मेहमान जोड़ें। समारोह, तारीखें और समूह \"समारोह और समूह\" चरण में हैं; दंपती के नाम और बाकी विवरण संदेश में जाते हैं।", "હવે મહેમાનો ઉમેરો. પ્રસંગો, તારીખો અને જૂથો \"પ્રસંગો અને જૂથો\" પગલામાં છે; દંપતીનાં નામ અને બાકીની વિગતો સંદેશમાં જાય છે."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }

}

private val PRESETS = listOf(
    "Ganesh Sthapana", "Mandap Muhurat", "Mehendi", "Haldi", "Mameru", "Sangeet", "Garba", "Wedding", "Reception",
    "ગણેશ સ્થાપના", "મંડપ મુહૂર્ત", "મહેંદી", "પીઠી", "મામેરું", "રાસ ગરબા", "શુભ લગ્ન", "સત્કાર સમારંભ",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FunctionDialog(initial: EventFunction, onSave: (EventFunction) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var date by remember { mutableStateOf(initial.date) }
    var dateText by remember { mutableStateOf(initial.dateText) }
    var time by remember { mutableStateOf(initial.time) }
    var venue by remember { mutableStateOf(initial.venue) }
    var address by remember { mutableStateOf(initial.address) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.name.isEmpty()) t("Add function", "समारोह जोड़ें", "પ્રસંગ ઉમેરો") else t("Edit function", "समारोह बदलें", "પ્રસંગ બદલો")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(t("Function", "समारोह", "પ્રસંગ")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PRESETS.forEach { p -> AssistChip(onClick = { name = p }, label = { Text(p) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(date?.let { ProjectLogic.formatDate(it, Lang.EN) } ?: t("Pick date", "तारीख चुनें", "તારીખ પસંદ કરો"))
                    }
                    if (date != null) IconButton(onClick = { date = null }) { Icon(Icons.Filled.Close, contentDescription = t("Clear date", "तारीख हटाएँ", "તારીખ કાઢો")) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickTime = true }, modifier = Modifier.weight(1f)) {
                        Text(if (time.isNotEmpty()) ProjectLogic.formatTime(time, Lang.EN) else t("Pick time (optional)", "समय चुनें (वैकल्पिक)", "સમય પસંદ કરો (વૈકલ્પિક)"))
                    }
                    if (time.isNotEmpty()) IconButton(onClick = { time = "" }) { Icon(Icons.Filled.Close, contentDescription = t("Clear time", "समय हटाएँ", "સમય કાઢો")) }
                }
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text(t("Date as written (optional)", "कार्ड पर लिखी तारीख (वैकल्पिक)", "કાર્ડ પર લખેલી તારીખ (વૈકલ્પિક)")) },
                    supportingText = { Text(t("E.g. a tithi like \"Magshar sud 5\". Used when no date is picked.", "जैसे तिथि \"मार्गशीर्ष शुक्ल 5\"। तब काम आती है जब तारीख न चुनी हो।", "જેમ કે તિથિ \"માગશર સુદ 5\". તારીખ પસંદ ન કરી હોય ત્યારે વપરાય છે.")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = venue, onValueChange = { venue = it }, label = { Text(t("Venue", "स्थान", "સ્થળ")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(t("Place / address", "जगह / पता", "જગ્યા / સરનામું")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(initial.copy(name = name.trim(), date = date, dateText = dateText.trim(), time = time, venue = venue.trim(), address = address.trim())) },
            ) { Text(t("Save", "सहेजें", "સાચવો")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
    )

    if (pickDate) {
        val initialMillis = date?.let { runCatching { LocalDate.parse(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull() }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    pickDate = false
                }) { Text(t("OK", "ठीक है", "બરાબર")) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
        ) { DatePicker(state = state) }
    }
    if (pickTime) {
        val parts = time.split(":").mapNotNull { it.toIntOrNull() }
        val state = rememberTimePickerState(initialHour = parts.getOrNull(0) ?: 19, initialMinute = parts.getOrNull(1) ?: 0, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text(t("Start time", "शुरू होने का समय", "શરૂ થવાનો સમય")) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    time = "%02d:%02d".format(state.hour, state.minute)
                    pickTime = false
                }) { Text(t("OK", "ठीक है", "બરાબર")) }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
        )
    }
}

/** A PDF with several pages: the host taps the page that has the name blank. */
@Composable
fun PdfPageDialog(choice: PdfChoice, onPick: (Int?) -> Unit) {
    Dialog(onDismissRequest = { onPick(null) }) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t("Which page gets the guest's name?", "मेहमान का नाम किस पेज पर आएगा?", "મહેમાનનું નામ કયા પાના પર આવશે?"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(t("That page is sent as the card photo.", "वही पेज कार्ड की फ़ोटो के रूप में भेजा जाएगा।", "તે જ પાનું કાર્ડના ફોટા તરીકે મોકલાશે."), style = MaterialTheme.typography.bodyMedium)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.heightIn(max = 420.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(choice.thumbnails) { i, thumb ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onPick(i) }) {
                            Image(
                                thumb.asImageBitmap(),
                                contentDescription = t("Page ${i + 1}", "पेज ${i + 1}", "પાનું ${i + 1}"),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            )
                            Text(t("Page ${i + 1}", "पेज ${i + 1}", "પાનું ${i + 1}"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                TextButton(onClick = { onPick(null) }, modifier = Modifier.align(Alignment.End)) { Text(t("Cancel", "रद्द करें", "રદ કરો")) }
            }
        }
    }
}
