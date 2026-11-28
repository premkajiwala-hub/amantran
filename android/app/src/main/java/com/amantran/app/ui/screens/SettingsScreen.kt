package com.amantran.app.ui.screens

import com.amantran.app.model.t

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
        if (ok) vm.loadContacts() else vm.message(t("Contacts permission wasn't given.", "कॉन्टैक्ट की अनुमति नहीं मिली।", "કોન્ટેક્ટની પરવાનગી ન મળી."))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t("Settings", "सेटिंग", "સેટિંગ"), fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Back", "पीछे", "પાછળ")) } },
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
            Section(title = t("App language", "ऐप की भाषा", "એપની ભાષા"), subtitle = t("Menus and help. Your message has its own language on the Message step.", "मेनू और मदद। आपके संदेश की भाषा संदेश चरण में अलग से चुनें।", "મેનુ અને મદદ. તમારા સંદેશની ભાષા સંદેશ પગલામાં અલગથી પસંદ કરો.")) {
                AppLanguagePicker(vm)
            }

            Section(title = t("Help & guide", "मदद और गाइड", "મદદ અને ગાઇડ")) {
                OutlinedButton(onClick = { vm.openOverlay(com.amantran.app.ui.Overlay.HELP) }, modifier = Modifier.fillMaxWidth()) { Text(t("How Amantran works", "Amantran कैसे काम करता है", "Amantran કેવી રીતે કામ કરે છે")) }
                OutlinedButton(onClick = { vm.openOverlay(com.amantran.app.ui.Overlay.GUIDE) }, modifier = Modifier.fillMaxWidth()) { Text(t("What happens in WhatsApp", "WhatsApp में क्या होता है", "WhatsApp માં શું થાય છે")) }
                OutlinedButton(onClick = { vm.openOverlay(com.amantran.app.ui.Overlay.WELCOME) }, modifier = Modifier.fillMaxWidth()) { Text(t("Replay the welcome tour", "स्वागत टूर फिर देखें", "સ્વાગત ટૂર ફરી જુઓ")) }
            }

            Section(title = t("Check this phone", "यह फ़ोन जाँचें", "આ ફોન તપાસો"), subtitle = t("Do this once before sending to guests.", "मेहमानों को भेजने से पहले एक बार कर लें।", "મહેમાનોને મોકલતાં પહેલાં એક વાર કરી લો.")) {
                Text(
                    when {
                        installed.isEmpty() -> t("✗ WhatsApp isn't installed.", "✗ WhatsApp इंस्टॉल नहीं है।", "✗ WhatsApp ઇન્સ્ટોલ નથી.")
                        installed.size == 2 -> t("✓ WhatsApp and WhatsApp Business are installed.", "✓ WhatsApp और WhatsApp Business इंस्टॉल हैं।", "✓ WhatsApp અને WhatsApp Business ઇન્સ્ટોલ છે.")
                        installed.first() == Project.WHATSAPP -> t("✓ WhatsApp is installed.", "✓ WhatsApp इंस्टॉल है।", "✓ WhatsApp ઇન્સ્ટોલ છે.")
                        else -> t("✓ WhatsApp Business is installed.", "✓ WhatsApp Business इंस्टॉल है।", "✓ WhatsApp Business ઇન્સ્ટોલ છે.")
                    },
                )
                val c = contacts
                Text(
                    when (c) {
                        is ContactsState.Loaded -> t("✓ Read ${c.rows.size} contacts", "✓ ${c.rows.size} कॉन्टैक्ट पढ़े", "✓ ${c.rows.size} કોન્ટેક્ટ વાંચ્યા") +
                            if (c.whatsappInfoAvailable) t(", ${c.rows.count { it.whatsapp }} on WhatsApp.", ", ${c.rows.count { it.whatsapp }} WhatsApp पर।", ", ${c.rows.count { it.whatsapp }} WhatsApp પર.") else t(". This phone doesn't show who's on WhatsApp; that's fine.", "। यह फ़ोन नहीं बताता कि कौन WhatsApp पर है; कोई बात नहीं।", ". આ ફોન બતાવતો નથી કે કોણ WhatsApp પર છે; વાંધો નહીં.")
                        is ContactsState.Failed -> "✗ ${c.message}"
                        ContactsState.Loading -> t("Reading contacts…", "कॉन्टैक्ट पढ़ रहे हैं…", "કોન્ટેક્ટ વાંચીએ છીએ…")
                        ContactsState.Idle -> t("Contacts not checked yet.", "कॉन्टैक्ट अभी जाँचे नहीं।", "કોન્ટેક્ટ હજી તપાસ્યા નથી.")
                    },
                )
                OutlinedButton(onClick = {
                    val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                    if (ok) vm.loadContacts() else permission.launch(Manifest.permission.READ_CONTACTS)
                }) { Text(t("Check contacts", "कॉन्टैक्ट जाँचें", "કોન્ટેક્ટ તપાસો")) }

                Text(t("Send a test card to yourself", "खुद को एक टेस्ट कार्ड भेजें", "પોતાને એક ટેસ્ટ કાર્ડ મોકલો"), style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = ownNumber,
                    onValueChange = { ownNumber = it },
                    label = { Text(t("Your WhatsApp number", "आपका WhatsApp नंबर", "તમારો WhatsApp નંબર")) },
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
                ) { Text(t("Send test card", "टेस्ट कार्ड भेजें", "ટેસ્ટ કાર્ડ મોકલો")) }
                if (project.card == null) {
                    Text(t("Choose your card first to send a test.", "टेस्ट भेजने के लिए पहले अपना कार्ड चुनें।", "ટેસ્ટ મોકલવા પહેલાં તમારું કાર્ડ પસંદ કરો."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (installed.size > 1) {
                Section(title = t("WhatsApp to send with", "किस WhatsApp से भेजें", "કયા WhatsApp થી મોકલવું")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = project.whatsappPackage == Project.WHATSAPP, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP) } }, label = { Text("WhatsApp") })
                        FilterChip(selected = project.whatsappPackage == Project.WHATSAPP_BUSINESS, onClick = { vm.update { it.copy(whatsappPackage = Project.WHATSAPP_BUSINESS) } }, label = { Text("WhatsApp Business") })
                    }
                }
            }

            Section(
                title = t("Card reading with AI (optional)", "AI से कार्ड पढ़ना (वैकल्पिक)", "AI થી કાર્ડ વાંચવું (વૈકલ્પિક)"),
                subtitle = t("Reads the couple, functions and dates from your card and finds the name blank. Needs your own Amantran server. Without it, place the name and type the details by hand.", "आपके कार्ड से जोड़े, समारोह और तारीखें पढ़ता है और नाम की खाली जगह ढूँढता है। इसके लिए अपना Amantran सर्वर चाहिए। इसके बिना नाम खुद रखें और जानकारी हाथ से लिखें।", "તમારા કાર્ડમાંથી જોડી, પ્રસંગો અને તારીખો વાંચે છે અને નામની ખાલી જગ્યા શોધે છે. તેના માટે પોતાનું Amantran સર્વર જોઈએ. તેના વિના નામ જાતે મૂકો અને વિગતો હાથે લખો."),
            ) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text(t("Server address", "सर्वर पता", "સર્વર સરનામું")) },
                    placeholder = { Text("https://amantran-xyz.vercel.app") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pilotCode,
                    onValueChange = { pilotCode = it },
                    label = { Text(t("Pilot code", "पायलट कोड", "પાયલટ કોડ")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testServer(serverUrl, pilotCode) }, enabled = serverUrl.isNotBlank()) { Text(t("Save and test", "सहेजें और जाँचें", "સાચવો અને તપાસો")) }
                    if (vm.settings.serverConfigured) {
                        TextButton(onClick = {
                            serverUrl = ""
                            pilotCode = ""
                            vm.settings.serverUrl = ""
                            vm.settings.pilotCode = ""
                            vm.message(t("Card reading turned off.", "कार्ड पढ़ना बंद किया।", "કાર્ડ વાંચવાનું બંધ કર્યું."))
                        }) { Text(t("Turn off", "बंद करें", "બંધ કરો")) }
                    }
                }
            }

            Section(title = t("Start over", "फिर से शुरू करें", "ફરીથી શરૂ કરો"), subtitle = t("Clears the card, guests and message on this phone.", "इस फ़ोन से कार्ड, मेहमान और संदेश हटा देता है।", "આ ફોનમાંથી કાર્ડ, મહેમાનો અને સંદેશ કાઢી નાખે છે.")) {
                OutlinedButton(onClick = { confirmReset = true }) { Text(t("Start a new list", "नई सूची शुरू करें", "નવી યાદી શરૂ કરો")) }
            }

            Text(
                t("Amantran ${BuildConfig.VERSION_NAME}. Card fonts from Google Fonts, under the SIL Open Font License.", "Amantran ${BuildConfig.VERSION_NAME}। कार्ड के फ़ॉन्ट Google Fonts से, SIL Open Font License के तहत।", "Amantran ${BuildConfig.VERSION_NAME}. કાર્ડના ફૉન્ટ Google Fonts માંથી, SIL Open Font License હેઠળ."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = t("Start over?", "फिर से शुरू करें?", "ફરીથી શરૂ કરવું?"),
            text = t("Your card, guest list and message will be removed from this phone. This can't be undone.", "आपका कार्ड, मेहमानों की सूची और संदेश इस फ़ोन से हट जाएँगे। इसे वापस नहीं किया जा सकता।", "તમારું કાર્ડ, મહેમાનોની યાદી અને સંદેશ આ ફોનમાંથી નીકળી જશે. આ પાછું નહીં થાય."),
            confirmLabel = t("Start over", "फिर से शुरू करें", "ફરીથી શરૂ કરો"),
            onConfirm = vm::startOver,
            onDismiss = { confirmReset = false },
        )
    }
}
