package com.amantran.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Guest
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus
import com.amantran.app.model.Step
import com.amantran.app.platform.WhatsApp
import com.amantran.app.ui.AppViewModel
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.Pill
import com.amantran.app.ui.components.Section
import com.amantran.app.ui.components.Tone
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun blockingIssue(g: Guest, all: List<Guest>): String? =
    ProjectLogic.guestIssues(g, all).firstOrNull { it in ProjectLogic.BLOCKING }

@Composable
fun SendScreen(vm: AppViewModel, project: Project) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guests = project.guests
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    val installed = remember { WhatsApp.installedPackages(context) }

    val sendable = guests.filter { blockingIssue(it, guests) == null }
    val sent = guests.count { it.sendStatus == SendStatus.SENT }
    val chosen = guests.firstOrNull { it.id == chosenId && it.sendStatus != SendStatus.SENT }
    val current = chosen ?: sendable.firstOrNull { it.sendStatus == SendStatus.PENDING }

    fun open(g: Guest, direct: Boolean) {
        scope.launch {
            val file = vm.prepareCard(g) ?: return@launch
            val text = ProjectLogic.messageFor(project, g)
            when (val r = WhatsApp.share(context, file, text, if (direct) g.e164 else null, project.whatsappPackage)) {
                WhatsApp.Result.Opened -> {
                    vm.awaitReturn(g.id)
                    chosenId = null
                }
                is WhatsApp.Result.Failed -> vm.message(r.message)
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$sent of ${guests.size} sent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(progress = { if (guests.isEmpty()) 0f else sent.toFloat() / guests.size }, modifier = Modifier.fillMaxWidth())
            }
        }
        if (installed.isEmpty()) {
            item { Banner("WhatsApp isn't installed on this phone. Install it to send the cards.", tone = Tone.WARNING) }
        } else if (installed.size > 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Send with", style = MaterialTheme.typography.labelLarge)
                    FilterChip(selected = project.whatsappPackage == Project.WHATSAPP, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP) } }, label = { Text("WhatsApp") })
                    FilterChip(selected = project.whatsappPackage == Project.WHATSAPP_BUSINESS, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP_BUSINESS) } }, label = { Text("Business") })
                }
            }
        }

        item {
            if (current == null) {
                val skipped = guests.count { it.sendStatus == SendStatus.SKIPPED || it.sendStatus == SendStatus.NOT_ON_WHATSAPP }
                val blocked = guests.size - sendable.size
                Banner(
                    when {
                        guests.isEmpty() -> "No guests yet."
                        sent == guests.size -> "All cards sent. Wonderful!"
                        else -> "Everyone you can send to is done." +
                            (if (skipped > 0) " $skipped skipped — tap one below to send it now." else "") +
                            (if (blocked > 0) " $blocked need a fix on the Names step." else "")
                    },
                    tone = if (sent == guests.size && guests.isNotEmpty()) Tone.GOOD else Tone.INFO,
                )
            } else {
                Section(title = "Next: ${current.name}", subtitle = current.phone) {
                    GuestPreview(vm, project, current)
                    Button(
                        onClick = { open(current, direct = true) },
                        enabled = installed.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, null)
                        Spacer(Modifier.width(10.dp))
                        Text("Open WhatsApp for ${current.name.substringBefore(' ').ifBlank { "this guest" }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "WhatsApp opens their chat with the card and message ready. Tap Send there, then come back: Amantran marks them sent and moves to the next guest.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.setSendStatus(current.id, SendStatus.SKIPPED); chosenId = null }, modifier = Modifier.weight(1f)) { Text("Skip") }
                        OutlinedButton(onClick = { vm.setSendStatus(current.id, SendStatus.NOT_ON_WHATSAPP); chosenId = null }, modifier = Modifier.weight(1f)) { Text("Not on WhatsApp") }
                    }
                    OutlinedButton(onClick = { open(current, direct = false) }, enabled = installed.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Text("Chat didn't open? Pick the chat myself")
                    }
                }
            }
        }

        item { Text("All guests", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp)) }
        items(guests, key = { it.id }) { g ->
            SendRow(
                g = g,
                issue = blockingIssue(g, guests),
                isCurrent = g.id == current?.id,
                onPick = { chosenId = g.id },
                onStatus = { vm.setSendStatus(g.id, it) },
                onFix = { vm.goTo(Step.NAMES) },
            )
        }
    }
}

@Composable
private fun SendRow(g: Guest, issue: String?, isCurrent: Boolean, onPick: () -> Unit, onStatus: (SendStatus) -> Unit, onFix: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isCurrent) colors.primaryContainer else colors.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().clickable(enabled = issue == null && g.sendStatus != SendStatus.SENT) { onPick() },
    ) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(g.name.ifBlank { "(no name)" }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        issue != null -> Pill(issue, colors.errorContainer, colors.onErrorContainer)
                        g.sendStatus == SendStatus.SENT -> Pill(
                            "Sent" + (g.sentAt?.let { " · " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: ""),
                            colors.tertiaryContainer, colors.onTertiaryContainer,
                        )
                        g.sendStatus == SendStatus.SKIPPED -> Pill("Skipped", colors.secondaryContainer, colors.onSecondaryContainer)
                        g.sendStatus == SendStatus.NOT_ON_WHATSAPP -> Pill("Not on WhatsApp", colors.secondaryContainer, colors.onSecondaryContainer)
                        isCurrent -> Pill("Next", colors.primary, colors.onPrimary)
                        else -> Pill("Waiting", colors.surfaceContainerHigh, colors.onSurfaceVariant)
                    }
                    Text(g.phone, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More for ${g.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (issue != null) {
                        DropdownMenuItem(text = { Text("Fix on the Names step") }, onClick = { menu = false; onFix() })
                    } else {
                        if (g.sendStatus != SendStatus.SENT) DropdownMenuItem(text = { Text("Send now") }, onClick = { menu = false; onPick() })
                        if (g.sendStatus != SendStatus.SENT) DropdownMenuItem(text = { Text("Mark as sent") }, onClick = { menu = false; onStatus(SendStatus.SENT) })
                        if (g.sendStatus != SendStatus.PENDING) DropdownMenuItem(text = { Text("Mark as not sent") }, onClick = { menu = false; onStatus(SendStatus.PENDING) })
                    }
                }
            }
        }
    }
}
