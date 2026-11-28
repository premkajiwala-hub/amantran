package com.amantran.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amantran.app.BuildConfig
import com.amantran.app.model.Project
import com.amantran.app.platform.WhatsApp
import com.amantran.app.ui.AppController
import com.amantran.app.ui.ContactsState
import com.amantran.app.ui.components.ConfirmDialog
import com.amantran.app.ui.components.LocalSnackbar
import com.amantran.app.ui.components.Section

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppController, onBack: () -> Unit) {
    val context = LocalContext.current
    val project by vm.project.collectAsStateWithLifecycle()
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val installed = remember { WhatsApp.installedPackages(context) }
    var serverUrl by remember { mutableStateOf(vm.settings.serverUrl) }
    var pilotCode by remember { mutableStateOf(vm.settings.pilotCode) }
    var ownNumber by remember { mutableStateOf(vm.settings.ownNumber) }
    var confirmReset by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.loadContacts() else vm.message("Contacts permission wasn't given.")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section(title = "Check this phone", subtitle = "Do this once before sending to guests.") {
                Text(
                    when {
                        installed.isEmpty() -> "✗ WhatsApp isn't installed."
                        installed.size == 2 -> "✓ WhatsApp and WhatsApp Business are installed."
                        installed.first() == Project.WHATSAPP -> "✓ WhatsApp is installed."
                        else -> "✓ WhatsApp Business is installed."
                    },
                )
                val c = contacts
                Text(
                    when (c) {
                        is ContactsState.Loaded -> "✓ Read ${c.rows.size} contacts" +
                            if (c.whatsappInfoAvailable) ", ${c.rows.count { it.whatsapp }} on WhatsApp." else ". This phone doesn't show who's on WhatsApp; that's fine."
                        is ContactsState.Failed -> "✗ ${c.message}"
                        ContactsState.Loading -> "Reading contacts…"
                        ContactsState.Idle -> "Contacts not checked yet."
                    },
                )
                OutlinedButton(onClick = {
                    val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                    if (ok) vm.loadContacts() else permission.launch(Manifest.permission.READ_CONTACTS)
                }) { Text("Check contacts") }

                Text("Send a test card to yourself", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = ownNumber,
                    onValueChange = { ownNumber = it },
                    label = { Text("Your WhatsApp number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = project.card != null && ownNumber.isNotBlank() && installed.isNotEmpty(),
                    onClick = {
                        vm.sendTestCard(ownNumber) { file, e164 ->
                            val r = WhatsApp.share(context, file, "Test card from Amantran: this is how guests will get it.", e164, project.whatsappPackage)
                            if (r is WhatsApp.Result.Failed) vm.message(r.message)
                        }
                    },
                ) { Text("Send test card") }
                if (project.card == null) {
                    Text("Choose your card first to send a test.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (installed.size > 1) {
                Section(title = "WhatsApp to send with") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = project.whatsappPackage == Project.WHATSAPP, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP) } }, label = { Text("WhatsApp") })
                        FilterChip(selected = project.whatsappPackage == Project.WHATSAPP_BUSINESS, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP_BUSINESS) } }, label = { Text("WhatsApp Business") })
                    }
                }
            }

            Section(
                title = "Card reading with AI (optional)",
                subtitle = "Reads the couple, functions and dates from your card and finds the name blank. Needs your own Amantran server. Without it, place the name and type the details by hand.",
            ) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Server address") },
                    placeholder = { Text("https://amantran-xyz.vercel.app") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pilotCode,
                    onValueChange = { pilotCode = it },
                    label = { Text("Pilot code") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testServer(serverUrl, pilotCode) }, enabled = serverUrl.isNotBlank()) { Text("Save and test") }
                    if (vm.settings.serverConfigured) {
                        TextButton(onClick = {
                            serverUrl = ""
                            pilotCode = ""
                            vm.settings.serverUrl = ""
                            vm.settings.pilotCode = ""
                            vm.message("Card reading turned off.")
                        }) { Text("Turn off") }
                    }
                }
            }

            Section(title = "Start over", subtitle = "Clears the card, guests and message on this phone.") {
                OutlinedButton(onClick = { confirmReset = true }) { Text("Start a new list") }
            }

            Text(
                "Amantran ${BuildConfig.VERSION_NAME}. Card fonts from Google Fonts, under the SIL Open Font License.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = "Start over?",
            text = "Your card, guest list and message will be removed from this phone. This can't be undone.",
            confirmLabel = "Start over",
            onConfirm = vm::startOver,
            onDismiss = { confirmReset = false },
        )
    }
}
