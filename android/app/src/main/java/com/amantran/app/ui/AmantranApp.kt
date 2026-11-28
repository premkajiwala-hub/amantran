package com.amantran.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import com.amantran.app.AmantranApplication
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.ui.screens.ConfirmSentDialog
import com.amantran.app.model.Project
import com.amantran.app.model.Step
import com.amantran.app.ui.components.BusyDialog
import com.amantran.app.ui.components.LocalSnackbar
import com.amantran.app.ui.screens.CardScreen
import com.amantran.app.ui.screens.ContactPickerScreen
import com.amantran.app.ui.screens.FunctionsScreen
import com.amantran.app.ui.screens.GuestsScreen
import com.amantran.app.ui.screens.MessageScreen
import com.amantran.app.ui.screens.NamePlacerScreen
import com.amantran.app.ui.screens.NamesScreen
import com.amantran.app.ui.screens.PdfPageDialog
import com.amantran.app.ui.screens.SendScreen
import com.amantran.app.ui.screens.SettingsScreen

@Composable
fun AmantranApp(vm: AppController = (LocalContext.current.applicationContext as AmantranApplication).controller) {
    val project by vm.project.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val overlay by vm.overlay.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val pdfChoice by vm.pdfChoice.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = m.text,
                actionLabel = m.actionLabel,
                withDismissAction = m.actionLabel == null,
                duration = if (m.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) m.onAction?.invoke()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.saveNow() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    if (!loaded) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        when (overlay) {
            Overlay.SETTINGS -> SettingsScreen(vm, onBack = vm::closeOverlay)
            Overlay.PLACE_NAME -> NamePlacerScreen(vm, onDone = vm::closeOverlay)
            Overlay.CONTACTS -> ContactPickerScreen(vm, onBack = vm::closeOverlay)
            null -> StepsScaffold(vm, project)
        }
    }

    // Android's back button: close the open page, else go to the previous step, else leave the app.
    BackHandler(enabled = overlay != null) { vm.closeOverlay() }
    BackHandler(enabled = overlay == null && project.step.previous != null) { vm.goTo(project.step.previous!!) }

    pdfChoice?.let { PdfPageDialog(it, onPick = vm::choosePdfPage) }
    val confirmId by vm.confirm.collectAsStateWithLifecycle()
    confirmId?.let { id ->
        project.guests.firstOrNull { it.id == id }?.let { g -> ConfirmSentDialog(g.name, onAnswer = { sent -> vm.confirmSent(id, sent) }) }
    }
    busy?.let { BusyDialog(it) }
}

/** What stops the host moving on from a step, or null when they can. */
fun blocker(project: Project, step: Step): String? = when (step) {
    Step.CARD -> when {
        project.card == null -> "Choose your card to continue"
        !project.namePlaced -> "Place the guest's name on the card"
        else -> null
    }
    Step.GUESTS -> if (project.guests.isEmpty()) "Add at least one guest" else null
    Step.NAMES, Step.FUNCTIONS -> null
    Step.MESSAGE -> when {
        project.message.body.isBlank() -> "Write a message"
        ProjectLogic.tagsMissingValues(project).isNotEmpty() ->
            "Give a value to " + ProjectLogic.tagsMissingValues(project).joinToString { "{$it}" }
        else -> null
    }
    Step.SEND -> null
}

/** Steps the host may jump to: every step up to the first one that isn't ready. */
fun reachable(project: Project, step: Step): Boolean =
    Step.entries.takeWhile { it != step }.all { blocker(project, it) == null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepsScaffold(vm: AppController, project: Project) {
    val step = project.step
    val block = blocker(project, step)
    val needsLook = if (step == Step.NAMES) project.guests.count { g -> ProjectLogic.guestIssues(g, project.guests).any { it in ProjectLogic.BLOCKING } } else 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(step.title, fontWeight = FontWeight.SemiBold)
                        Text("Step ${step.ordinal + 1} of ${Step.entries.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    if (step.previous != null) {
                        IconButton(onClick = { vm.goTo(step.previous!!) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to ${step.previous!!.title}")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { vm.openOverlay(Overlay.SETTINGS) }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    val hint = block ?: if (needsLook > 0) "$needsLook guest${if (needsLook == 1) "" else "s"} can't be sent until fixed" else null
                    if (hint != null) {
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (step.previous != null) {
                            OutlinedButton(onClick = { vm.goTo(step.previous!!) }, contentPadding = PaddingValues(horizontal = 16.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Back")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        step.next?.let { next ->
                            Button(onClick = { vm.goTo(next) }, enabled = block == null) {
                                Text("Next: ${next.short}")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize()) {
            StepIndicator(project, onJump = vm::goTo)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (step) {
                    Step.CARD -> CardScreen(vm, project)
                    Step.GUESTS -> GuestsScreen(vm, project)
                    Step.NAMES -> NamesScreen(vm, project)
                    Step.FUNCTIONS -> FunctionsScreen(vm, project)
                    Step.MESSAGE -> MessageScreen(vm, project)
                    Step.SEND -> SendScreen(vm, project)
                }
            }
        }
    }
}

@Composable
private fun StepIndicator(project: Project, onJump: (Step) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Step.entries.forEach { s ->
            val current = s == project.step
            val done = s.ordinal < project.step.ordinal
            val canGo = reachable(project, s)
            val colors = MaterialTheme.colorScheme
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(if (current) colors.primary else if (done) colors.primaryContainer else colors.surfaceContainerHigh)
                    .clickable(enabled = canGo && !current) { onJump(s) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (current) colors.onPrimary else if (done) colors.onPrimaryContainer else if (canGo) colors.onSurface else colors.outline
                if (done) Icon(Icons.Filled.Check, null, tint = fg, modifier = Modifier.size(14.dp))
                else Text("${s.ordinal + 1}", color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Text(s.short, color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
