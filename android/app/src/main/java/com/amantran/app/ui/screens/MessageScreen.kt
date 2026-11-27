package com.amantran.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.Templates
import com.amantran.app.model.Guest
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import com.amantran.app.ui.AppViewModel
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.CardPicture
import com.amantran.app.ui.components.ConfirmDialog
import com.amantran.app.ui.components.Section
import com.amantran.app.ui.components.Tone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageScreen(vm: AppViewModel, project: Project) {
    val edits by vm.edits.collectAsStateWithLifecycle()
    var switchTo by remember { mutableStateOf<Lang?>(null) }
    val sampleGuest = project.guests.firstOrNull()

    fun loadDefault(lang: Lang) {
        vm.update { p -> p.copy(message = p.message.copy(language = lang, body = Templates.DEFAULTS.getValue(lang), edited = false)) }
        vm.bumpEdits()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Section(title = "Language", subtitle = "Sent with every card as the photo's caption.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Lang.entries.forEach { lang ->
                    FilterChip(
                        selected = project.message.language == lang,
                        onClick = {
                            if (lang == project.message.language) return@FilterChip
                            if (project.message.edited) switchTo = lang else loadDefault(lang)
                        },
                        label = { Text(lang.native) },
                    )
                }
            }
        }

        key(edits, project.message.language) {
            MessageEditor(vm, project)
        }

        Section(title = "How it looks", subtitle = sampleGuest?.let { "For ${it.name}" } ?: "Add guests to see their message") {
            if (sampleGuest != null) {
                GuestPreview(vm, project, sampleGuest)
            }
        }
    }

    switchTo?.let { lang ->
        ConfirmDialog(
            title = "Use the ${lang.english} message?",
            text = "This replaces the message you wrote with the ready-made ${lang.english} one.",
            confirmLabel = "Replace",
            onConfirm = { loadDefault(lang) },
            onDismiss = { switchTo = null },
            dismissLabel = "Keep mine",
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageEditor(vm: AppViewModel, project: Project) {
    var field by remember { mutableStateOf(TextFieldValue(project.message.body)) }
    val unknown = Templates.unknownPlaceholders(field.text)

    fun push(v: TextFieldValue) {
        field = v
        vm.update { p -> p.copy(message = p.message.copy(body = v.text, edited = true)) }
    }

    Section(title = "Message", subtitle = "Words in {curly brackets} change for each guest.") {
        OutlinedTextField(
            value = field,
            onValueChange = { push(it) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
        )
        if (unknown.isNotEmpty()) {
            Banner("Amantran doesn't know ${unknown.joinToString { "{$it}" }}. Use the buttons below to insert the right ones.", tone = Tone.WARNING)
        }
        Text("Insert", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Templates.PLACEHOLDERS.forEach { ph ->
                AssistChip(
                    onClick = {
                        val token = "{${ph.key}}"
                        val sel = field.selection
                        val text = field.text.replaceRange(sel.min, sel.max, token)
                        push(TextFieldValue(text, TextRange(sel.min + token.length)))
                    },
                    label = { Text(ph.label) },
                )
            }
        }
        TextButton(onClick = {
            val lang = project.message.language
            vm.update { p -> p.copy(message = p.message.copy(body = Templates.DEFAULTS.getValue(lang), edited = false)) }
            vm.bumpEdits()
        }) { Text("Reset to the ready-made message") }
    }
}

@Composable
fun MessageBubble(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFDCF8C6)).padding(12.dp),
        color = Color(0xFF111B21),
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** A guest's card and message, as they'll receive them. */
@Composable
fun GuestPreview(vm: AppViewModel, project: Project, guest: Guest) {
    val bitmap by produceState<Bitmap?>(null, guest.id, guest.name, guest.extras, project.slots, project.card?.revision) {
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
