package com.amantran.app.ui.screens

import com.amantran.app.model.t
import androidx.compose.foundation.shape.RoundedCornerShape
import com.amantran.app.ui.theme.Palette
import androidx.compose.material3.CircularProgressIndicator
import com.amantran.app.model.Lang

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.amantran.app.model.TextSlot
import com.amantran.app.model.SlotKind
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableStateListOf
import com.amantran.app.ui.components.MessageBubble
import com.amantran.app.model.SlotTweak
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.amantran.app.logic.SendQueue
import com.amantran.app.ui.components.ConfirmDialog
import androidx.compose.material3.Checkbox
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Guest
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus
import com.amantran.app.model.Step
import com.amantran.app.platform.NextGuestBubble
import com.amantran.app.platform.WhatsApp
import com.amantran.app.ui.AppController
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.FormattedMessageField
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Section
import com.amantran.app.ui.components.Tone
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun blockingIssue(g: Guest, all: List<Guest>): String? =
    ProjectLogic.guestIssues(g, all).firstOrNull { it in ProjectLogic.BLOCKING }

@Composable
fun SendScreen(vm: AppController, project: Project) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guests = project.guests
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by remember { mutableStateOf<String?>(null) }
    val installed = remember { WhatsApp.installedPackages(context) }
    var bubbleAllowed by remember { mutableStateOf(NextGuestBubble.canShow(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { bubbleAllowed = NextGuestBubble.canShow(context) }

    val sendable = guests.filter { blockingIssue(it, guests) == null }
    val sent = guests.count { it.sendStatus == SendStatus.SENT }
    val total = SendQueue.total(project)
    val remaining = SendQueue.remaining(project)
    var resending by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    val chosen = guests.firstOrNull { it.id == chosenId && it.sendStatus != SendStatus.SENT }
    var filter by rememberSaveable { mutableStateOf<StatusFilter?>(null) }
    val current = chosen ?: vm.nextToSend(project)

    fun open(g: Guest, direct: Boolean) {
        scope.launch { if (vm.openWhatsApp(context, g, direct)) chosenId = null }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            StatusSection(guests, filter, onFilter = { filter = if (filter == it) null else it })
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val sentOfTotal = total - remaining
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("$sentOfTotal of $total sent", "$total में से $sentOfTotal भेजे", "$total માંથી $sentOfTotal મોકલ્યા"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(t("$remaining remaining", "$remaining बाकी", "$remaining બાકી"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LinearProgressIndicator(progress = { if (total == 0) 0f else sentOfTotal.toFloat() / total }, modifier = Modifier.fillMaxWidth())
            }
        }
        if (installed.isEmpty()) {
            item { Banner(t("WhatsApp isn't installed on this phone. Install it to send the cards.", "इस फ़ोन में WhatsApp नहीं है। कार्ड भेजने के लिए इसे इंस्टॉल करें।", "આ ફોનમાં WhatsApp નથી. કાર્ડ મોકલવા તેને ઇન્સ્ટોલ કરો."), tone = Tone.WARNING) }
        } else if (installed.size > 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Send with", "इससे भेजें", "આનાથી મોકલો"), style = MaterialTheme.typography.labelLarge)
                    FilterChip(selected = project.whatsappPackage == Project.WHATSAPP, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP) } }, label = { Text("WhatsApp") })
                    FilterChip(selected = project.whatsappPackage == Project.WHATSAPP_BUSINESS, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP_BUSINESS) } }, label = { Text("Business") })
                }
            }
        }
        if (!bubbleAllowed && current != null) {
            item {
                Section(
                    title = t("Send faster with the Next guest button", "अगला मेहमान बटन से जल्दी भेजें", "આગળનો મહેમાન બટનથી ઝડપથી મોકલો"),
                    subtitle = t("A small Amantran panel floats over WhatsApp: after you tap Send there, tap \"Sent · next guest\" and the next chat opens. Previous, Next and Skip move between guests.", "WhatsApp के ऊपर एक छोटा Amantran पैनल रहता है: वहाँ Send दबाने के बाद \"भेजा · अगला मेहमान\" दबाएँ और अगली चैट खुल जाएगी। पिछला, अगला और छोड़ें से मेहमानों के बीच जाएँ।", "WhatsApp ઉપર એક નાનું Amantran પેનલ રહે છે: ત્યાં Send દબાવ્યા પછી \"મોકલ્યું · આગળનો મહેમાન\" દબાવો અને આગળની ચેટ ખુલશે. પાછળનું, આગળનું અને છોડો થી મહેમાનો વચ્ચે જાઓ."),
                ) {
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }) { Text(t("Allow \"Display over other apps\"", "\"दूसरे ऐप के ऊपर दिखाएँ\" की अनुमति दें", "\"બીજી એપ ઉપર બતાવો\" ની પરવાનગી આપો")) }
                    Text(
                        t("Find Amantran in the list and switch it on, then come back. Without it, Amantran asks \"Did it send?\" each time you return.", "सूची में Amantran ढूँढकर चालू करें, फिर वापस आएँ। इसके बिना, हर बार लौटने पर Amantran पूछेगा \"क्या भेजा गया?\"", "યાદીમાં Amantran શોધીને ચાલુ કરો, પછી પાછા આવો. તેના વિના, દરેક વખતે પાછા આવતાં Amantran પૂછશે \"મોકલાયું?\""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            if (current == null) {
                SentSummary(project, onResend = { resending = true }, onReset = { resetting = true }, onFix = { vm.goTo(Step.NAMES) })
            } else {
                Section(title = t("Next: ${current.name}", "अगला: ${current.name}", "આગળ: ${current.name}"), subtitle = current.phone) {
                    Button(
                        onClick = { open(current, direct = true) },
                        enabled = installed.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, null)
                        Spacer(Modifier.width(10.dp))
                        Text(t("Send Message on WhatsApp", "WhatsApp पर संदेश भेजें", "WhatsApp પર સંદેશ મોકલો"))
                    }
                    Text(
                        if (bubbleAllowed) t("WhatsApp opens their chat with the card and message ready. Tap Send there, then tap \"Sent · next guest\" on the Amantran panel.", "WhatsApp में उनकी चैट कार्ड और संदेश के साथ खुलेगी। वहाँ Send दबाएँ, फिर Amantran पैनल पर \"भेजा · अगला मेहमान\" दबाएँ।", "WhatsApp માં તેમની ચેટ કાર્ડ અને સંદેશ સાથે ખુલશે. ત્યાં Send દબાવો, પછી Amantran પેનલ પર \"મોકલ્યું · આગળનો મહેમાન\" દબાવો.")
                        else t("WhatsApp opens their chat with the card and message ready. Tap Send there, then come back and confirm.", "WhatsApp में उनकी चैट कार्ड और संदेश के साथ खुलेगी। वहाँ Send दबाएँ, फिर वापस आकर पक्का करें।", "WhatsApp માં તેમની ચેટ કાર્ડ અને સંદેશ સાથે ખુલશે. ત્યાં Send દબાવો, પછી પાછા આવીને ખાતરી કરો."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.setSendStatus(current.id, SendStatus.SKIPPED); chosenId = null }, modifier = Modifier.weight(1f)) { Text(t("Skip", "छोड़ें", "છોડો")) }
                        OutlinedButton(onClick = { vm.setSendStatus(current.id, SendStatus.NOT_ON_WHATSAPP); chosenId = null }, modifier = Modifier.weight(1f)) { Text(t("Not on WhatsApp", "WhatsApp पर नहीं", "WhatsApp પર નથી")) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t("What they'll get", "उन्हें क्या मिलेगा", "તેમને શું મળશે"), style = MaterialTheme.typography.labelLarge)
                        if (current.editedForThisGuest) Pill(t("Edited for this guest", "इस मेहमान के लिए बदला", "આ મહેમાન માટે બદલ્યું"), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { editingId = current.id }) {
                            Icon(Icons.Filled.Edit, null, Modifier.padding(end = 6.dp))
                            Text(t("Edit", "बदलें", "બદલો"))
                        }
                    }
                    GuestPreview(vm, project, current)
                    TextButton(onClick = { open(current, direct = false) }, enabled = installed.isNotEmpty()) {
                        Text(t("Chat didn't open? Pick the chat myself", "चैट नहीं खुली? चैट खुद चुनें", "ચેટ ન ખુલી? ચેટ જાતે પસંદ કરો"))
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(filter?.label ?: t("All guests", "सभी मेहमान", "બધા મહેમાનો"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (filter != null) TextButton(onClick = { filter = null }) { Text(t("Show all", "सभी दिखाएँ", "બધા બતાવો")) }
            }
        }
        val shownGuests = filter?.let { f -> guests.filter { f.matches(it, guests) } } ?: guests
        if (shownGuests.isEmpty()) item { Banner(t("No guests here.", "यहाँ कोई मेहमान नहीं।", "અહીં કોઈ મહેમાન નથી.")) }
        items(shownGuests, key = { it.id }) { g ->
            SendRow(
                g = g,
                issue = blockingIssue(g, guests),
                isCurrent = g.id == current?.id,
                onPick = { chosenId = g.id },
                onEdit = { editingId = g.id },
                onStatus = { vm.setSendStatus(g.id, it) },
                onFix = { vm.goTo(Step.NAMES) },
            )
        }
    }

    editingId?.let { id ->
        project.guests.firstOrNull { it.id == id }?.let { g -> GuestEditDialog(vm, project, g, onDismiss = { editingId = null }) }
            ?: run { editingId = null }
    }
    if (resending) ResendDialog(guests.filter { it.sendStatus == SendStatus.SENT }, onResend = { vm.resend(it) }, onDismiss = { resending = false })
    if (resetting) {
        ConfirmDialog(
            title = t("Mark everyone as not sent?", "सबको न भेजा हुआ मानें?", "બધાને ન મોકલેલા ગણવા?"),
            text = t(
                "All $sent guests who already got their card will be sent it again if you send to them, so they'd get it twice. Use Resend instead to pick just the ones who need it.",
                "जिन $sent मेहमानों को कार्ड मिल चुका है, उन्हें फिर भेजने पर दो बार मिलेगा। सिर्फ़ ज़रूरी मेहमान चुनने के लिए \"फिर भेजें\" इस्तेमाल करें।",
                "જે $sent મહેમાનોને કાર્ડ મળી ગયું છે, તેમને ફરી મોકલતાં બે વાર મળશે. ફક્ત જરૂરી મહેમાન પસંદ કરવા \"ફરી મોકલો\" વાપરો.",
            ),
            confirmLabel = t("Reset all", "सब रीसेट करें", "બધું રીસેટ કરો"),
            onConfirm = vm::resetAll,
            onDismiss = { resetting = false },
        )
    }
}

/** Shown when nobody is left to send to: how many got their card, who didn't, and what next. */
@Composable
private fun SentSummary(project: Project, onResend: () -> Unit, onReset: () -> Unit, onFix: () -> Unit) {
    val guests = project.guests
    if (guests.isEmpty()) {
        Banner(t("No guests yet.", "अभी कोई मेहमान नहीं।", "હજી કોઈ મહેમાન નથી."))
        return
    }
    val sent = guests.count { it.sendStatus == SendStatus.SENT }
    val notSent = guests.filter { it.sendStatus != SendStatus.SENT }
    val blocked = notSent.count { blockingIssue(it, guests) != null }
    Section(
        title = if (SendQueue.allSent(project) && notSent.isEmpty()) t("All cards sent. Wonderful!", "सारे कार्ड भेज दिए। बहुत बढ़िया!", "બધાં કાર્ડ મોકલાઈ ગયાં. ખૂબ સરસ!")
        else t("Everyone you can send to is done", "जिन्हें भेज सकते थे, सबको भेज दिया", "જેમને મોકલી શકાય તે બધાને મોકલાઈ ગયું"),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryTile(sent.toString(), t("Sent", "भेजे गए", "મોકલેલા"), Palette.GreenTint, Palette.Green, Modifier.weight(1f))
            SummaryTile(notSent.size.toString(), t("Not sent", "नहीं भेजे", "ન મોકલેલા"), Palette.Fill, Palette.Secondary, Modifier.weight(1f))
        }
        if (notSent.isNotEmpty()) {
            Text(
                t("Not sent: ", "नहीं भेजे: ", "ન મોકલેલા: ") + notSent.joinToString { it.name.ifBlank { it.phone } },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                t("Tap one in the list below to send it now.", "अभी भेजने के लिए नीचे की सूची में किसी पर टैप करें।", "હમણાં મોકલવા નીચેની યાદીમાં કોઈ પર ટૅપ કરો.") +
                    if (blocked > 0) t(" $blocked need a fix first.", " $blocked को पहले ठीक करना है।", " $blocked ને પહેલા સુધારવાના છે.") else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (blocked > 0) TextButton(onClick = onFix) { Text(t("Fix on the Names step", "नाम चरण में ठीक करें", "નામ પગલામાં સુધારો")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onResend, enabled = sent > 0, modifier = Modifier.weight(1f)) { Text(t("Resend…", "फिर भेजें…", "ફરી મોકલો…"), maxLines = 1) }
            OutlinedButton(onClick = onReset, enabled = sent > 0, modifier = Modifier.weight(1f)) { Text(t("Reset all", "सब रीसेट करें", "બધું રીસેટ કરો"), maxLines = 1, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun SummaryTile(value: String, label: String, tint: Color, fg: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(tint).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = fg)
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

/** Picks guests who already got their card, to mark them as not sent so they can be sent again. */
@Composable
private fun ResendDialog(sent: List<Guest>, onResend: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Send again to…", "इन्हें फिर भेजें…", "આમને ફરી મોકલો…")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    t("Tick who should get their card again. They're marked as not sent; the others stay sent.", "जिन्हें कार्ड फिर भेजना है उन पर टिक करें। उन्हें न भेजा हुआ माना जाएगा; बाकी भेजे हुए रहेंगे।", "જેમને કાર્ડ ફરી મોકલવું છે તેમના પર ટિક કરો. તેમને ન મોકલેલા ગણાશે; બાકી મોકલેલા રહેશે."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.height(320.dp)) {
                    items(sent, key = { it.id }) { g ->
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = if (g.id in picked) picked - g.id else picked + g.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = g.id in picked, onCheckedChange = { picked = if (g.id in picked) picked - g.id else picked + g.id })
                            Column(Modifier.weight(1f)) {
                                Text(g.name.ifBlank { g.phone }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    g.phone + (g.sentAt?.let { " · " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onResend(picked); onDismiss() }, enabled = picked.isNotEmpty()) {
                Text(t("Mark ${picked.size} as not sent", "${picked.size} को न भेजा मानें", "${picked.size} ને ન મોકલેલા ગણો"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) } },
    )
}

/** The groups in Message status. Failed includes guests marked "Not on WhatsApp". */
enum class StatusFilter {
    SENT, SKIPPED, FAILED, WAITING;

    val label: String
        get() = when (this) {
            SENT -> t("Sent", "भेजे गए", "મોકલેલા")
            SKIPPED -> t("Skipped", "छोड़े गए", "છોડેલા")
            FAILED -> t("Failed", "नहीं गए", "ન ગયેલા")
            WAITING -> t("Waiting", "बाकी", "બાકી")
        }

    fun matches(g: Guest, all: List<Guest>): Boolean = when (this) {
        SENT -> g.sendStatus == SendStatus.SENT
        SKIPPED -> g.sendStatus == SendStatus.SKIPPED
        FAILED -> g.sendStatus == SendStatus.FAILED || g.sendStatus == SendStatus.NOT_ON_WHATSAPP
        // Guests held back (a landline, no usable number...) wait on the Names step, not here,
        // so Waiting agrees with "remaining".
        WAITING -> g.sendStatus == SendStatus.PENDING && blockingIssue(g, all) == null
    }
}

/** Message status: how many are sent, skipped, failed and still waiting. Tap one to list them. */
@Composable
private fun StatusSection(guests: List<Guest>, selected: StatusFilter?, onFilter: (StatusFilter) -> Unit) {
    Section(title = t("Message status", "संदेश की स्थिति", "સંદેશની સ્થિતિ"), subtitle = t("Tap a box to see those guests. Skipped and failed ones can be sent again from the list.", "उन मेहमानों को देखने के लिए किसी बॉक्स पर टैप करें। छोड़े और न गए मेहमानों को सूची से फिर भेज सकते हैं।", "તે મહેમાનો જોવા કોઈ બૉક્સ પર ટૅપ કરો. છોડેલા અને ન ગયેલા મહેમાનોને યાદીમાંથી ફરી મોકલી શકો.")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusFilter.entries.forEach { f ->
                val (tint, fg) = when (f) {
                    StatusFilter.SENT -> Palette.GreenTint to Palette.Green
                    StatusFilter.SKIPPED -> Palette.AmberTint to Palette.Amber
                    StatusFilter.FAILED -> Palette.RoseTint to Palette.RoseDeep
                    StatusFilter.WAITING -> Palette.Fill to Palette.Secondary
                }
                Column(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tint)
                        .then(if (selected == f) Modifier.border(2.dp, fg, RoundedCornerShape(14.dp)) else Modifier)
                        .clickable { onFilter(f) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(guests.count { f.matches(it, guests) }.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = fg)
                    Text(f.label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
                }
            }
        }
    }
}

/** Asked when the host comes back from WhatsApp: only a "Yes" counts the guest as sent. */
@Composable
fun ConfirmSentDialog(name: String, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text(t("Did the card reach $name?", "क्या कार्ड $name तक पहुँचा?", "શું કાર્ડ $name સુધી પહોંચ્યું?")) },
        text = { Text(t("Only tap Yes if you pressed Send in WhatsApp. If you backed out, they stay on the list to send later.", "हाँ तभी दबाएँ जब आपने WhatsApp में Send दबाया हो। अगर वापस आ गए, तो वे बाद में भेजने के लिए सूची में रहेंगे।", "હા ત્યારે જ દબાવો જ્યારે તમે WhatsApp માં Send દબાવ્યું હોય. જો પાછા આવી ગયા, તો તેઓ પછી મોકલવા યાદીમાં રહેશે.")) },
        confirmButton = { Button(onClick = { onAnswer(true) }) { Text(t("Yes, sent", "हाँ, भेजा", "હા, મોકલ્યું")) } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text(t("No, not sent", "नहीं, नहीं भेजा", "ના, નથી મોકલ્યું")) } },
    )
}

/**
 * Changes one guest's card text and message without touching the template or anyone else.
 * Leaving a box as the template says keeps it following the template.
 */
@Composable
private fun GuestEditDialog(vm: AppController, project: Project, guest: Guest, onDismiss: () -> Unit) {
    val preview by vm.preview.collectAsStateWithLifecycle()
    val slotTexts = remember(guest.id) {
        project.slots.associate { it.id to mutableStateOf(ProjectLogic.slotText(project, it, guest, guest.name)) }
    }
    val tweaks = remember(guest.id) { mutableStateMapOf<String, SlotTweak>().apply { putAll(guest.slotTweaks) } }
    // Text boxes added to this guest's card only; their words live in defaultValue.
    val extras = remember(guest.id) { mutableStateListOf<TextSlot>().apply { addAll(guest.extraSlots) } }
    var selectedSlot by remember(guest.id) { mutableStateOf(project.nameSlot?.id ?: project.slots.firstOrNull()?.id) }
    var message by remember(guest.id) { mutableStateOf(TextFieldValue(ProjectLogic.messageFor(project, guest))) }

    fun edited(): Guest = guest.copy(
        cardOverrides = project.slots.mapNotNull { s ->
            val text = slotTexts.getValue(s.id).value
            if (text == ProjectLogic.templateSlotText(project, s, guest)) null else s.id to text
        }.toMap(),
        slotTweaks = tweaks.toMap(),
        extraSlots = extras.filter { it.defaultValue.isNotBlank() },
        messageOverride = message.text.takeIf { it != ProjectLogic.templateMessageFor(project, guest) },
    )

    fun extraIndex(id: String) = extras.indexOfFirst { it.id == id }

    /** Where a box is now on this guest's card: moved for them, or as the template has it. */
    fun place(id: String): SlotTweak? {
        extras.getOrNull(extraIndex(id))?.let { return SlotTweak(it.x, it.y, it.width, it.size) }
        return tweaks[id] ?: project.slots.firstOrNull { it.id == id }?.let { SlotTweak(it.x, it.y, it.width, it.size) }
    }

    fun setPlace(id: String, t: SlotTweak) {
        val i = extraIndex(id)
        if (i >= 0) extras[i] = extras[i].copy(x = t.x, y = t.y, width = t.width, size = t.size) else tweaks[id] = t
    }

    fun addText() {
        val base = ProjectLogic.slotsFor(project, edited()).let { all -> all.firstOrNull { it.id == selectedSlot } ?: all.firstOrNull() }
            ?: TextSlot.defaultName()
        val slot = base.copy(
            id = "own-" + System.currentTimeMillis(),
            kind = SlotKind.EXTRA,
            label = t("Text ${extras.size + 1}", "टेक्स्ट ${extras.size + 1}", "લખાણ ${extras.size + 1}"),
            y = (base.y + 0.07f).coerceAtMost(0.95f),
            size = base.size * 0.7f,
            maxLines = 2,
            defaultValue = t("Your text", "आपका टेक्स्ट", "તમારું લખાણ"),
        )
        extras += slot
        selectedSlot = slot.id
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text(t("Cancel", "रद्द करें", "રદ કરો")) }
                    Text(t("Edit for ${guest.name}", "${guest.name} के लिए बदलें", "${guest.name} માટે બદલો"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Button(onClick = {
                        val g = edited()
                        vm.updateGuest(guest.id) {
                            it.copy(cardOverrides = g.cardOverrides, slotTweaks = g.slotTweaks, extraSlots = g.extraSlots, messageOverride = g.messageOverride)
                        }
                        onDismiss()
                    }) { Text(t("Save", "सहेजें", "સાચવો")) }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Banner(t("Changes here are for ${guest.name} only. Your template and other guests stay the same.", "यहाँ के बदलाव सिर्फ़ ${guest.name} के लिए हैं। आपका मूल कार्ड और बाकी मेहमान वैसे ही रहेंगे।", "અહીંના ફેરફાર ફક્ત ${guest.name} માટે છે. તમારું મૂળ કાર્ડ અને બાકીના મહેમાનો એમ જ રહેશે."))
                    Section(title = t("Their card", "उनका कार्ड", "તેમનું કાર્ડ"), subtitle = t("Drag any text to move it, or tap where it should go. Add text for this guest only.", "किसी भी टेक्स्ट को खींचकर हिलाएँ, या जहाँ चाहिए वहाँ टैप करें। सिर्फ़ इस मेहमान के लिए टेक्स्ट जोड़ें।", "કોઈ પણ લખાણ ખેંચીને ખસેડો, અથવા જ્યાં જોઈએ ત્યાં ટૅપ કરો. ફક્ત આ મહેમાન માટે લખાણ ઉમેરો.")) {
                        val current = edited().copy(extraSlots = extras.toList())
                        val bmp = preview
                        if (bmp != null) {
                            SlotCanvas(
                                preview = bmp,
                                slots = ProjectLogic.slotsFor(project, current),
                                texts = project.slots.associate { it.id to slotTexts.getValue(it.id).value } + extras.associate { it.id to it.defaultValue },
                                selectedId = selectedSlot,
                                onSelect = { selectedSlot = it },
                                onMove = { id, dx, dy ->
                                    place(id)?.let { t -> setPlace(id, t.copy(x = (t.x + dx).coerceIn(0f, 1f), y = (t.y + dy).coerceIn(0f, 1f))) }
                                },
                                onTap = { fx, fy ->
                                    val id = selectedSlot ?: return@SlotCanvas
                                    place(id)?.let { t -> setPlace(id, t.copy(x = fx.coerceIn(0f, 1f), y = fy.coerceIn(0f, 1f))) }
                                },
                            )
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (project.slots + extras).forEach { s ->
                                FilterChip(selected = s.id == selectedSlot, onClick = { selectedSlot = s.id }, label = { Text(s.label) })
                            }
                            AssistChip(onClick = ::addText, label = { Text(t("Add text", "टेक्स्ट जोड़ें", "લખાણ ઉમેરો")) }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
                        }
                        selectedSlot?.let { id ->
                            val i = extraIndex(id)
                            if (i >= 0) {
                                OutlinedTextField(
                                    value = extras[i].defaultValue,
                                    onValueChange = { v -> extraIndex(id).takeIf { it >= 0 }?.let { extras[it] = extras[it].copy(defaultValue = v) } },
                                    label = { Text(t("Text on this card", "इस कार्ड पर टेक्स्ट", "આ કાર્ડ પર લખાણ")) },
                                    placeholder = { Text(t("e.g. With love, Ramesh kaka", "जैसे सप्रेम, रमेश काका", "જેમ કે સપ્રેમ, રમેશ કાકા")) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                val state = slotTexts.getValue(id)
                                val label = project.slots.firstOrNull { it.id == id }?.label.orEmpty()
                                OutlinedTextField(value = state.value, onValueChange = { state.value = it }, label = { Text(t("$label on this card", "इस कार्ड पर $label", "આ કાર્ડ પર $label")) }, modifier = Modifier.fillMaxWidth())
                            }
                            place(id)?.let { t ->
                                Text(t("Text size", "टेक्स्ट का आकार", "લખાણનું કદ"), style = MaterialTheme.typography.bodyMedium)
                                Slider(value = t.size.coerceIn(0.012f, 0.12f), onValueChange = { v -> setPlace(id, t.copy(size = v)) }, valueRange = 0.012f..0.12f)
                                Text(t("Width of the box", "बॉक्स की चौड़ाई", "બૉક્સની પહોળાઈ"), style = MaterialTheme.typography.bodyMedium)
                                Slider(value = t.width.coerceIn(0.1f, 1f), onValueChange = { v -> setPlace(id, t.copy(width = v)) }, valueRange = 0.1f..1f)
                            }
                            if (i >= 0) {
                                Text(t("Colour", "रंग", "રંગ"), style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    listOf(0xFF7A1626, 0xFF000000, 0xFFB8860B, 0xFF1F3A68, 0xFFFFFFFF).map { it.toInt() }.forEach { c ->
                                        Box(
                                            Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                                                .border(if (extras[i].color == c) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                                .clickable { extraIndex(id).takeIf { it >= 0 }?.let { extras[it] = extras[it].copy(color = c) } },
                                        )
                                    }
                                }
                                TextButton(onClick = {
                                    extras.removeAt(i)
                                    selectedSlot = project.nameSlot?.id ?: project.slots.firstOrNull()?.id
                                }) { Text(t("Remove this text", "यह टेक्स्ट हटाएँ", "આ લખાણ કાઢો"), color = MaterialTheme.colorScheme.error) }
                            }
                        }
                        OutlinedButton(onClick = {
                            tweaks.clear()
                            extras.clear()
                            selectedSlot = project.nameSlot?.id ?: project.slots.firstOrNull()?.id
                            project.slots.forEach { s -> slotTexts.getValue(s.id).value = ProjectLogic.templateSlotText(project, s, guest) }
                        }) { Text(t("Reset card to the template", "कार्ड को मूल रूप पर लौटाएँ", "કાર્ડને મૂળ રૂપ પર પાછું લાવો")) }
                    }
                    Section(title = t("Their message", "उनका संदेश", "તેમનો સંદેશ")) {
                        Text(
                            t("${guest.name} gets the ${guest.language.english} message. Change it here for them alone, or move them to another language on the Languages step.", "${guest.name} को ${guest.language.native} संदेश मिलेगा। सिर्फ़ उनके लिए यहाँ बदलें, या भाषा चरण में उन्हें दूसरी भाषा में डालें।", "${guest.name} ને ${guest.language.native} સંદેશ મળશે. ફક્ત તેમના માટે અહીં બદલો, અથવા ભાષા પગલામાં તેમને બીજી ભાષામાં મૂકો."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FormattedMessageField(value = message, onChange = { message = it })
                        MessageBubble(message.text)
                        OutlinedButton(onClick = {
                            message = TextFieldValue(ProjectLogic.templateMessageFor(project, guest))
                        }) {
                            Text(t("Reset message to the template", "संदेश को मूल रूप पर लौटाएँ", "સંદેશને મૂળ રૂપ પર પાછો લાવો"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SendRow(
    g: Guest,
    issue: String?,
    isCurrent: Boolean,
    onPick: () -> Unit,
    onEdit: () -> Unit,
    onStatus: (SendStatus) -> Unit,
    onFix: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isCurrent) colors.primaryContainer else colors.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().clickable(enabled = issue == null && g.sendStatus != SendStatus.SENT) { onPick() },
    ) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(g.name.ifBlank { t("(no name)", "(नाम नहीं)", "(નામ નથી)") }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        issue != null -> Pill(issue, colors.errorContainer, colors.onErrorContainer)
                        g.sendStatus == SendStatus.SENT -> Pill(
                            t("Sent", "भेजा", "મોકલ્યું") + (g.sentAt?.let { " · " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: ""),
                            colors.tertiaryContainer, colors.onTertiaryContainer,
                        )
                        g.sendStatus == SendStatus.SKIPPED -> Pill(t("Skipped", "छोड़ा", "છોડ્યું"), Palette.AmberTint, Palette.Amber)
                        g.sendStatus == SendStatus.FAILED -> Pill(t("Failed", "नहीं गया", "ન ગયું"), colors.errorContainer, colors.onErrorContainer)
                        g.sendStatus == SendStatus.NOT_ON_WHATSAPP -> Pill(t("Not on WhatsApp", "WhatsApp पर नहीं", "WhatsApp પર નથી"), colors.secondaryContainer, colors.onSecondaryContainer)
                        isCurrent -> Pill(t("Next", "अगला", "આગળ"), colors.primary, colors.onPrimary)
                        else -> Pill(t("Waiting", "बाकी", "બાકી"), colors.surfaceContainerHigh, colors.onSurfaceVariant)
                    }
                    if (g.editedForThisGuest) Pill(t("Edited", "बदला", "બદલ્યું"), colors.secondaryContainer, colors.onSecondaryContainer)
                    Text("${g.language.native} · ${g.phone}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = t("More for ${g.name}", "${g.name} के लिए और", "${g.name} માટે વધુ")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (issue != null) {
                        DropdownMenuItem(text = { Text(t("Fix on the Names step", "नाम चरण में ठीक करें", "નામ પગલામાં સુધારો")) }, onClick = { menu = false; onFix() })
                    } else {
                        if (g.sendStatus != SendStatus.SENT) DropdownMenuItem(text = { Text(t("Send now", "अभी भेजें", "હમણાં મોકલો")) }, onClick = { menu = false; onPick() })
                        DropdownMenuItem(text = { Text(t("Edit card or message for this guest", "इस मेहमान का कार्ड या संदेश बदलें", "આ મહેમાનનું કાર્ડ કે સંદેશ બદલો")) }, onClick = { menu = false; onEdit() })
                        if (g.sendStatus != SendStatus.SENT) DropdownMenuItem(text = { Text(t("Mark as sent", "भेजा हुआ मानें", "મોકલેલું ગણો")) }, onClick = { menu = false; onStatus(SendStatus.SENT) })
                        if (g.sendStatus != SendStatus.PENDING) DropdownMenuItem(text = { Text(t("Mark as not sent", "न भेजा हुआ मानें", "ન મોકલેલું ગણો")) }, onClick = { menu = false; onStatus(SendStatus.PENDING) })
                    }
                }
            }
        }
    }
}
