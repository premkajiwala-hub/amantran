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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.amantran.app.model.continueTo
import com.amantran.app.model.label
import com.amantran.app.model.stepOf
import com.amantran.app.model.t
import com.amantran.app.ui.components.PrimaryButton
import com.amantran.app.ui.screens.HelpScreen
import com.amantran.app.ui.screens.WelcomeScreen
import com.amantran.app.ui.screens.WhatsAppGuideScreen
import com.amantran.app.ui.theme.Palette
import com.amantran.app.logic.Messages
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.SendQueue
import com.amantran.app.ui.screens.LanguagesScreen
import com.amantran.app.ui.screens.ReviewScreen
import com.amantran.app.ui.screens.ConfirmSentDialog
import com.amantran.app.model.Project
import com.amantran.app.model.Step
import com.amantran.app.ui.components.BusyDialog
import com.amantran.app.ui.components.LocalSnackbar
import com.amantran.app.ui.screens.CardScreen
import com.amantran.app.ui.screens.ContactPickerScreen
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
            Overlay.HELP -> HelpScreen(vm, project.step, onClose = vm::closeOverlay)
            Overlay.GUIDE -> WhatsAppGuideScreen(onClose = { vm.openOverlay(if (vm.settings.onboarded) Overlay.HELP else Overlay.WELCOME) })
            Overlay.WELCOME -> WelcomeScreen(vm)
            null -> StepsScaffold(vm, project)
        }
    }

    // Android's back button: close the open page, else go to the previous step, else leave the app.
    BackHandler(enabled = overlay != null) { if (overlay == Overlay.WELCOME) vm.finishWelcome() else vm.closeOverlay() }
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
        project.card == null -> t("Choose your card to continue", "आगे बढ़ने के लिए कार्ड चुनें", "આગળ વધવા માટે કાર્ડ પસંદ કરો")
        !project.namePlaced -> t("Place the guest's name on the card", "कार्ड पर मेहमान के नाम की जगह तय करें", "કાર્ડ પર મહેમાનના નામની જગ્યા નક્કી કરો")
        else -> null
    }
    Step.GUESTS -> if (project.guests.isEmpty()) t("Add at least one guest", "कम से कम एक मेहमान जोड़ें", "ઓછામાં ઓછો એક મહેમાન ઉમેરો") else null
    Step.NAMES -> null
    Step.LANGUAGES -> null
    Step.MESSAGE -> {
        val empty = ProjectLogic.languagesWithoutMessage(project)
        val stale = ProjectLogic.languagesInUse(project).filter { Messages.isStale(project.message, it) }
        when {
            empty.isNotEmpty() -> {
                val names = empty.joinToString { it.english }
                val native = empty.joinToString { it.native }
                t("Write the $names message: guests get it", "$native संदेश लिखें: मेहमानों को यही मिलेगा", "$native સંદેશ લખો: મહેમાનોને એ જ મળશે")
            }
            ProjectLogic.tagsMissingValues(project).isNotEmpty() -> {
                val tags = ProjectLogic.tagsMissingValues(project).joinToString { "{$it}" }
                t("Give a value to $tags", "$tags का मान भरें", "$tags ની કિંમત ભરો")
            }
            stale.isNotEmpty() -> {
                val names = stale.joinToString { it.english }
                val native = stale.joinToString { it.native }
                t("The $names translation is out of date", "$native अनुवाद पुराना है", "$native અનુવાદ જૂનો છે")
            }
            else -> null
        }
    }
    Step.REVIEW -> if (SendQueue.route(project).isEmpty()) {
        t("No guest can be sent to yet", "अभी किसी मेहमान को नहीं भेजा जा सकता", "હજી કોઈ મહેમાનને મોકલી શકાતું નથી")
    } else null
    Step.SEND -> null
}

/** A note under the Continue button that doesn't stop the host, or null. */
fun warning(project: Project, step: Step): String? = when (step) {
    Step.NAMES, Step.REVIEW -> {
        val n = project.guests.count { g -> ProjectLogic.guestIssues(g, project.guests).any { it in ProjectLogic.BLOCKING } }
        if (n > 0) t(
            "$n guest(s) can't be sent until fixed",
            "$n मेहमान ठीक किए बिना नहीं भेजे जा सकते",
            "$n મહેમાન સુધાર્યા વિના મોકલી શકાશે નહીં",
        ) else null
    }
    Step.MESSAGE -> ProjectLogic.tagIssues(project).filter { it.lang in ProjectLogic.languagesInUse(project) }.map { it.lang }.distinct()
        .takeIf { it.isNotEmpty() }
        ?.let { langs -> t("Check the tags in ${langs.joinToString { it.english }}", "${langs.joinToString { it.native }} में टैग जाँचें", "${langs.joinToString { it.native }} માં ટૅગ તપાસો") }
    else -> null
}

/** Steps the host may jump to: every step up to the first one that isn't ready. */
fun reachable(project: Project, step: Step): Boolean =
    Step.entries.takeWhile { it != step }.all { blocker(project, it) == null }

@Composable
private fun StepsScaffold(vm: AppController, project: Project) {
    val step = project.step
    val translating by vm.translating.collectAsStateWithLifecycle()
    // Not while a message guests get is being translated: what would be sent isn't ready yet.
    val block = if (step == Step.MESSAGE && translating.any { it in ProjectLogic.languagesInUse(project) }) {
        t("Translating your message…", "आपका संदेश अनुवाद हो रहा है…", "તમારા સંદેશનો અનુવાદ થાય છે…")
    } else blocker(project, step)

    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(horizontal = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (step.previous != null) {
                            IconButton(onClick = { vm.goTo(step.previous!!) }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, t("Back", "पीछे", "પાછળ"), tint = Palette.Rose, modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                    Text(
                        stepOf(step.ordinal + 1, Step.entries.size),
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(onClick = { vm.openOverlay(Overlay.HELP) }) {
                        Icon(Icons.Outlined.Info, t("Help for this step", "इस चरण की मदद", "આ પગલાની મદદ"), tint = Palette.Rose, modifier = Modifier.size(26.dp))
                    }
                    IconButton(onClick = { vm.openOverlay(Overlay.SETTINGS) }) {
                        Icon(Icons.Outlined.Settings, t("Settings", "सेटिंग", "સેટિંગ"), tint = Palette.Rose, modifier = Modifier.size(24.dp))
                    }
                }
                StepProgress(project, onJump = vm::goTo)
                Text(step.label, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp))
            }
        },
        bottomBar = {
            val next = step.next
            val hint = block ?: warning(project, step)
            if (next != null || hint != null) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                    if (hint != null) {
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp).fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                    if (next != null) PrimaryButton(
                        if (next == Step.SEND) t("Start sending", "भेजना शुरू करें", "મોકલવાનું શરૂ કરો") else continueTo(next),
                        onClick = { vm.goTo(next) },
                        enabled = block == null,
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize()) {
            when (step) {
                Step.CARD -> CardScreen(vm, project)
                Step.GUESTS -> GuestsScreen(vm, project)
                Step.NAMES -> NamesScreen(vm, project)
                Step.LANGUAGES -> LanguagesScreen(vm, project)
                Step.MESSAGE -> MessageScreen(vm, project)
                Step.REVIEW -> ReviewScreen(vm, project)
                Step.SEND -> SendScreen(vm, project)
            }
        }
    }
}

/** One thin bar per step: filled up to the current one. Tap a reached step to jump back. */
@Composable
private fun StepProgress(project: Project, onJump: (Step) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Step.entries.forEach { s ->
            val canGo = reachable(project, s) && s != project.step
            Box(
                Modifier
                    .weight(1f)
                    .height(20.dp)
                    .clickable(enabled = canGo) { onJump(s) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (s.ordinal <= project.step.ordinal) Palette.Rose else Color(0xFFD1D1D6)),
                )
            }
        }
    }
}
