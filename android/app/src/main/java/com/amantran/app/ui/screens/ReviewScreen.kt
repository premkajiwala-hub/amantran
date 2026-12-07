package com.amantran.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.SendQueue
import com.amantran.app.model.Guest
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus
import com.amantran.app.model.Step
import com.amantran.app.model.guestsCount
import com.amantran.app.model.t
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Section
import com.amantran.app.ui.components.Tone
import com.amantran.app.ui.theme.Palette

/** The last look before sending: who gets which message, grouped by language. */
@Composable
fun ReviewScreen(vm: AppController, project: Project) {
    var previewing by remember { mutableStateOf<String?>(null) }
    var fixing by remember { mutableStateOf<String?>(null) }
    val guests = project.guests
    val route = SendQueue.route(project).map { it.id }.toSet()
    val toSend = SendQueue.route(project).count { it.sendStatus != SendStatus.SENT }
    val blocked = guests.count { it.id !in route }
    val inUse = ProjectLogic.languagesInUse(project)
    val issues = ProjectLogic.tagIssues(project).filter { it.lang in inUse }

    fun editMessage(lang: Lang) {
        vm.showLanguage(lang)
        vm.goTo(Step.MESSAGE)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Section(
                title = if (toSend == 0 && route.isNotEmpty()) t("Everyone has their card", "सबको कार्ड मिल चुका है", "બધાને કાર્ડ મળી ગયું છે")
                else t("${guestsCount(toSend)} will get a card", "${guestsCount(toSend)} को कार्ड जाएगा", "${guestsCount(toSend)} ને કાર્ડ જશે"),
                subtitle = t("Tap a guest to see exactly what they'll get.", "कोई मेहमान दबाकर देखें कि उन्हें ठीक-ठीक क्या मिलेगा।", "કોઈ મહેમાન દબાવીને જુઓ કે તેમને બરાબર શું મળશે."),
            ) {
                Lang.entries.filter { it in inUse }.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.native, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Pill(originLabel(project.message.of(l)), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(guestsCount(project.guests.count { it.language == l }), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editMessage(project.message.language.takeIf { it in inUse } ?: inUse.firstOrNull() ?: Lang.EN) }, modifier = Modifier.weight(1f)) {
                        Text(t("Edit message", "संदेश बदलें", "સંદેશ બદલો"), maxLines = 1)
                    }
                    OutlinedButton(onClick = { vm.goTo(Step.LANGUAGES) }, modifier = Modifier.weight(1f)) {
                        Text(t("Edit languages", "भाषा बदलें", "ભાષા બદલો"), maxLines = 1)
                    }
                }
            }
        }
        if (blocked > 0) {
            item {
                Banner(
                    t("$blocked can't be sent: no name, no usable number, a landline, not on WhatsApp, or the same number twice. Fix them on the Names step.", "$blocked को नहीं भेजा जा सकता: नाम नहीं, सही नंबर नहीं, लैंडलाइन, WhatsApp पर नहीं, या एक ही नंबर दो बार। उन्हें नाम चरण में ठीक करें।", "$blocked ને મોકલી શકાતું નથી: નામ નથી, સાચો નંબર નથી, લેન્ડલાઇન, WhatsApp પર નથી, કે એક જ નંબર બે વાર. તેમને નામ પગલામાં સુધારો."),
                    tone = Tone.WARNING,
                )
            }
        }
        if (issues.isNotEmpty()) {
            item {
                Banner(
                    t("Some tags look wrong in ${issues.map { it.lang }.distinct().joinToString { it.english }}. Check the message before sending.", "${issues.map { it.lang }.distinct().joinToString { it.native }} में कुछ टैग गलत लगते हैं। भेजने से पहले संदेश जाँचें।", "${issues.map { it.lang }.distinct().joinToString { it.native }} માં કેટલાક ટૅગ ખોટા લાગે છે. મોકલતા પહેલા સંદેશ તપાસો."),
                    tone = Tone.WARNING,
                )
            }
        }
        val sentAlready = guests.count { it.sendStatus == SendStatus.SENT }
        if (sentAlready > 0) {
            item {
                Banner(t("$sentAlready already sent; they won't be sent again.", "$sentAlready पहले ही भेजे जा चुके हैं; उन्हें दोबारा नहीं भेजा जाएगा।", "$sentAlready પહેલેથી મોકલાઈ ગયા છે; તેમને ફરી નહીં મોકલાય."))
            }
        }
        Lang.entries.filter { it in inUse }.forEach { l ->
            val inGroup = guests.filter { it.language == l }
            item(key = "head-${l.code}") {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.native, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(guestsCount(inGroup.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { editMessage(l) }) {
                        Icon(Icons.Filled.Edit, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t("${l.native} message", "${l.native} संदेश", "${l.native} સંદેશ"), maxLines = 1)
                    }
                }
            }
            items(inGroup, key = { it.id }) { g ->
                ReviewRow(
                    g = g,
                    issue = ProjectLogic.guestIssues(g, guests).firstOrNull { it in ProjectLogic.BLOCKING },
                    onOpen = { previewing = g.id },
                    onRemove = { vm.removeGuest(g.id) },
                )
            }
        }
    }

    previewing?.let { id ->
        guests.firstOrNull { it.id == id }?.let { g ->
            AlertDialog(
                onDismissRequest = { previewing = null },
                title = { Text(t("What ${ProjectLogic.nameIn(g, g.language)} gets", "${ProjectLogic.nameIn(g, g.language)} को क्या मिलेगा", "${ProjectLogic.nameIn(g, g.language)} ને શું મળશે"), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            t("${g.language.english} message · ${g.phone}", "${g.language.native} संदेश · ${g.phone}", "${g.language.native} સંદેશ · ${g.phone}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        GuestPreview(vm, project, g)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { fixing = g.id }) { Text(t("Fix name", "नाम ठीक करें", "નામ સુધારો"), maxLines = 1) }
                            OutlinedButton(onClick = { previewing = null; editMessage(g.language) }) { Text(t("Edit message", "संदेश बदलें", "સંદેશ બદલો"), maxLines = 1) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { previewing = null }) { Text(t("Done", "ठीक है", "બરાબર")) } },
                dismissButton = {
                    TextButton(onClick = { previewing = null; vm.removeGuest(g.id) }) {
                        Text(t("Remove from list", "सूची से हटाएँ", "યાદીમાંથી કાઢો"), color = MaterialTheme.colorScheme.error)
                    }
                },
            )
        } ?: run { previewing = null }
    }
    fixing?.let { id ->
        guests.firstOrNull { it.id == id }?.let { g -> NameFixDialog(vm, project, g, onDismiss = { fixing = null }) } ?: run { fixing = null }
    }
}

@Composable
private fun ReviewRow(g: Guest, issue: String?, onOpen: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shownName = ProjectLogic.nameIn(g, g.language)
    Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(shownName.ifBlank { t("(no name)", "(नाम नहीं)", "(નામ નથી)") }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        issue != null -> Pill(issue, colors.errorContainer, colors.onErrorContainer)
                        g.sendStatus == SendStatus.SENT -> Pill(t("Sent", "भेजा", "મોકલ્યું"), Palette.GreenTint, Palette.Green)
                        else -> Unit
                    }
                    if (g.editedForThisGuest) Pill(t("Edited", "बदला", "બદલ્યું"), colors.secondaryContainer, colors.onSecondaryContainer)
                    Text(g.phone, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, t("Remove ${g.name}", "${g.name} हटाएँ", "${g.name} કાઢો"), tint = colors.onSurfaceVariant)
            }
        }
    }
}
