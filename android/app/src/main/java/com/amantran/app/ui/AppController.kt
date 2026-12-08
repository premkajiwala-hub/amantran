package com.amantran.app.ui

import com.amantran.app.model.t

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import com.amantran.app.data.ProjectStore
import com.amantran.app.data.SettingsStore
import com.amantran.app.logic.Import
import com.amantran.app.logic.MessageTranslate
import com.amantran.app.logic.Templates
import com.amantran.app.logic.ImportRow
import com.amantran.app.logic.Phone
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.TranslationCheckFailed
import com.amantran.app.logic.MessageTranslator
import com.amantran.app.logic.NameMemory
import com.amantran.app.logic.NameSpeller
import com.amantran.app.logic.Messages
import com.amantran.app.logic.SendQueue
import com.amantran.app.model.MessageOrigin
import com.amantran.app.logic.Translit
import com.amantran.app.model.CardInfo
import com.amantran.app.model.Guest
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus
import com.amantran.app.model.SlotKind
import com.amantran.app.model.Step
import com.amantran.app.model.TextSlot
import com.amantran.app.platform.CardLoadException
import com.amantran.app.platform.CardLoader
import com.amantran.app.platform.CardPainter
import com.amantran.app.platform.IndicXlit
import com.amantran.app.platform.Phonebook
import com.amantran.app.platform.NextGuestBubble
import com.amantran.app.platform.OnDeviceTranslator
import com.amantran.app.platform.SendLog
import com.amantran.app.logic.WhatsAppNumbers
import com.amantran.app.platform.WhatsApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Full-screen pages that open on top of the six steps. Back closes them. */
enum class Overlay { SETTINGS, PLACE_NAME, CONTACTS, HELP, GUIDE, WELCOME }

data class UiMessage(val text: String, val actionLabel: String? = null, val onAction: (() -> Unit)? = null)

/** A PDF with several pages: the host picks the page that has the guest's name. */
data class PdfChoice(val uri: Uri, val fileName: String, val thumbnails: List<Bitmap>)

/** One contact in the picker, with the number Amantran would use. */
data class PickRow(
    val key: String,
    val name: String,
    val number: String,
    val e164: String?,
    val whatsapp: Boolean,
    val otherNumbers: Int,
)

sealed interface ContactsState {
    data object Idle : ContactsState
    data object Loading : ContactsState
    data class Loaded(val rows: List<PickRow>, val whatsappInfoAvailable: Boolean) : ContactsState
    data class Failed(val message: String) : ContactsState
}

/**
 * Holds the project and everything the screens do with it. It lives as long as the app's
 * process (not just the screen), so the Next-guest bubble keeps working while WhatsApp is open.
 */
class AppController(private val app: Application) {
    companion object {
        /** What the name box says before there are guests: where to put it, not a made-up name. */
        const val PLACE_HINT = "Drag me to the name blank"
        /** The name on previews of the card before any guests are added. */
        const val SAMPLE_NAME = "Guest's name"
    }

    private val context: Application get() = app
    private val viewModelScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = ProjectStore(app)
    val settings = SettingsStore(app)

    private val _project = MutableStateFlow(ProjectLogic.newProject())
    val project: StateFlow<Project> = _project.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Text for the t("please wait", "कृपया रुकें", "કૃપા કરી રાહ જુઓ") dialog; null when nothing is running. */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _overlay = MutableStateFlow<Overlay?>(null)
    val overlay: StateFlow<Overlay?> = _overlay.asStateFlow()

    /** The card at screen size, for previews and for placing the name. */
    private val _preview = MutableStateFlow<Bitmap?>(null)
    val preview: StateFlow<Bitmap?> = _preview.asStateFlow()

    private val _pdfChoice = MutableStateFlow<PdfChoice?>(null)
    val pdfChoice: StateFlow<PdfChoice?> = _pdfChoice.asStateFlow()

    private val _contacts = MutableStateFlow<ContactsState>(ContactsState.Idle)
    val contacts: StateFlow<ContactsState> = _contacts.asStateFlow()

    /**
     * Bumped when the project changes from outside a text box (AI reading, name conversion, start
     * over), so screens reload their text boxes. Typing never bumps it, so the cursor never jumps.
     */
    private val _edits = MutableStateFlow(0)
    val edits: StateFlow<Int> = _edits.asStateFlow()

    fun bumpEdits() {
        _edits.value++
    }

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UiMessage> = _messages

    private var fullCard: Pair<Long, Bitmap>? = null
    private val cardLock = Mutex()
    private var saveJob: Job? = null
    /** One save at a time, each writing the project as it is then. */
    private val saveLock = Mutex()

    /** How guests' names are spelled, kept across events: the host's corrections and IndicXlit's answers. */
    private val nameMemory by lazy { NameMemory.load(File(app.filesDir, "name_memory.json"), IndicXlit.VERSION) }
    /** One round of name spelling at a time, so the model is open once. */
    private val spellLock = Mutex()
    /** Set when the name model can't run on this phone; the spelling rules are used then. */
    @Volatile private var xlitBroken = false

    init {
        viewModelScope.launch {
            val (p, preview) = withContext(Dispatchers.IO) { store.load() to CardLoader.loadPreview(store.cardFile) }
            // A card record without its picture (e.g. storage cleared) means choosing the card again.
            var loaded = if (p.card != null && preview == null) p.copy(card = null, step = Step.CARD) else p
            // Names written by the old translator could be translated by meaning ("Dad" as "पिता");
            // drop them once so every name is spelled by sound instead.
            if (!settings.namesSpelled) {
                loaded = loaded.copy(guests = loaded.guests.map { it.copy(nativeNames = emptyMap()) })
                settings.namesSpelled = true
                store.save(loaded)
            }
            // Names spelled by the phone's translator before IndicXlit are spelled again. The host's
            // own spellings stay, and are remembered for later events from now on.
            if (!settings.namesByXlit) {
                val respelled = loaded.copy(guests = loaded.guests.map { it.copy(spelledNames = emptyMap()) })
                withContext(Dispatchers.IO) {
                    respelled.guests.forEach { g ->
                        if (g.name.isNotBlank() && ProjectLogic.inEnglishLetters(g.name)) {
                            g.nativeNames.forEach { (l, n) -> if (l != Lang.EN && n.isNotBlank()) nameMemory.rememberHost(l, g.name, n) }
                        }
                    }
                    nameMemory.save()
                    store.save(respelled)
                }
                loaded = respelled
                settings.namesByXlit = true
            }
            _project.value = loaded
            _preview.value = preview
            if (!settings.onboarded) _overlay.value = Overlay.WELCOME
            _loaded.value = true
            // Amantran was closed while a guest's chat was open: ask whether it was sent.
            askAboutAwaiting()
            if (loaded.step in setOf(Step.NAMES, Step.LANGUAGES, Step.REVIEW, Step.SEND)) refreshWhatsAppNumbers()
            // Names not spelled yet (new guests, or spelled again after an update) are ready before sending.
            ProjectLogic.languagesInUse(loaded).forEach { spellGuestNames(it) }
        }
    }

    fun message(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _messages.tryEmit(UiMessage(text, actionLabel, onAction))
    }

    // ---------- Project changes ----------

    fun update(transform: (Project) -> Project) {
        _project.update(transform)
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            saveLock.withLock { store.save(_project.value) }
        }
    }

    /** Saves straight away, e.g. when the app goes to the background. */
    fun saveNow() {
        if (!_loaded.value) return
        saveJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) { saveLock.withLock { store.save(_project.value) } }
    }

    fun goTo(step: Step) {
        update { it.copy(step = step) }
        when (step) {
            Step.LANGUAGES -> ProjectLogic.languagesInUse(_project.value).forEach { spellGuestNames(it) }
            Step.MESSAGE -> showLanguage(_project.value.message.language)
            Step.REVIEW -> {
                ensureTagTranslations()
                ProjectLogic.languagesInUse(_project.value).forEach { spellGuestNames(it) }
                refreshWhatsAppNumbers()
            }
            Step.SEND -> {
                ProjectLogic.languagesInUse(_project.value).forEach { spellGuestNames(it) }
                refreshWhatsAppNumbers()
            }
            Step.NAMES -> refreshWhatsAppNumbers()
            else -> Unit
        }
    }

    /**
     * Uses the numbers WhatsApp itself lists in the phone's contacts: a guest WhatsApp knows gets
     * WhatsApp's exact number (fixing a wrong or missing country code) and is marked as on WhatsApp.
     * Only reads the phone's contacts if Amantran may; nothing leaves the phone.
     */
    fun refreshWhatsAppNumbers() {
        val allowed = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!allowed || _project.value.guests.isEmpty()) return
        viewModelScope.launch {
            val index = try {
                withContext(Dispatchers.IO) { WhatsAppNumbers.Index(WhatsAppNumbers.fromJids(Phonebook.whatsappJids(context))) }
            } catch (e: Exception) {
                SendLog.add("wa.numbers.failed", "error" to e.toString())
                return@launch
            }
            val before = _project.value
            val (after, changes) = WhatsAppNumbers.apply(before, index)
            val marked = after.guests.zip(before.guests).count { (a, b) -> a.onWhatsApp == true && b.onWhatsApp != true }
            SendLog.add("wa.numbers", "listed" to index.all.size, "guests" to before.guests.size, "markedOnWA" to marked, "numbersFixed" to changes.size)
            changes.forEach { SendLog.add("wa.number.fixed", "guest" to it.guestId, "was" to it.before, "now" to it.after) }
            if (changes.isEmpty() && marked == 0) return@launch
            update { WhatsAppNumbers.apply(it, index).first }
            saveNow()
        }
    }

    fun openOverlay(o: Overlay) {
        _overlay.value = o
    }

    fun closeOverlay() {
        if (_overlay.value == Overlay.PLACE_NAME) update { it.copy(namePlaced = it.card != null) }
        _overlay.value = null
    }

    /** Changes the language of the app's own screens. */
    fun setAppLanguage(lang: Lang) {
        settings.appLanguage = lang.code
        com.amantran.app.model.L10n.lang = lang
    }

    fun finishWelcome() {
        settings.onboarded = true
        _overlay.value = null
    }

    fun startOver() {
        saveJob?.cancel()
        translations.values.forEach { it.cancel() }
        translations.clear()
        _translating.value = emptySet()
        _translateErrors.value = emptyMap()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { saveLock.withLock { store.clear() } }
            fullCard = null
            _preview.value = null
            _project.value = ProjectLogic.newProject()
            bumpEdits()
            _overlay.value = null
            message(t("Started a new invitation list.", "नई निमंत्रण सूची शुरू की।", "નવી આમંત્રણ યાદી શરૂ કરી."))
        }
    }

    // ---------- Card ----------

    fun pickCard(uri: Uri) {
        viewModelScope.launch {
            _busy.value = t("Opening your card…", "आपका कार्ड खुल रहा है…", "તમારું કાર્ડ ખૂલે છે…")
            try {
                val name = withContext(Dispatchers.IO) { CardLoader.displayName(context, uri) }
                val isPdf = withContext(Dispatchers.IO) { CardLoader.isPdf(context, uri) }
                if (isPdf) {
                    val pages = withContext(Dispatchers.IO) { CardLoader.pdfPageCount(context, uri) }
                    if (pages > 1) {
                        val thumbs = withContext(Dispatchers.IO) {
                            (0 until minOf(pages, 12)).map { CardLoader.renderPdfPage(context, uri, it, longSide = 360) }
                        }
                        _pdfChoice.value = PdfChoice(uri, name, thumbs)
                        return@launch
                    }
                    saveCard(withContext(Dispatchers.IO) { CardLoader.renderPdfPage(context, uri, 0) }, name)
                } else {
                    saveCard(withContext(Dispatchers.IO) { CardLoader.decodeImage(context, uri) }, name)
                }
            } catch (e: CardLoadException) {
                message(e.message ?: t("Couldn't open this file.", "यह फ़ाइल नहीं खुली।", "આ ફાઇલ ન ખૂલી."))
            } catch (e: OutOfMemoryError) {
                message(t("This file is too big to open. Try a smaller photo or PDF.", "यह फ़ाइल बहुत बड़ी है। छोटी फ़ोटो या PDF आज़माएँ।", "આ ફાઇલ બહુ મોટી છે. નાનો ફોટો કે PDF અજમાવો."))
            } catch (e: Exception) {
                message(t("Couldn't open this file. Try a JPG, PNG or PDF.", "यह फ़ाइल नहीं खुली। JPG, PNG या PDF आज़माएँ।", "આ ફાઇલ ન ખૂલી. JPG, PNG કે PDF અજમાવો."))
            } finally {
                _busy.value = null
            }
        }
    }

    fun choosePdfPage(index: Int?) {
        val choice = _pdfChoice.value ?: return
        _pdfChoice.value = null
        if (index == null) return
        viewModelScope.launch {
            _busy.value = t("Opening page ${index + 1}…", "पेज ${index + 1} खुल रहा है…", "પેજ ${index + 1} ખૂલે છે…")
            try {
                saveCard(withContext(Dispatchers.IO) { CardLoader.renderPdfPage(context, choice.uri, index) }, "${choice.fileName} · page ${index + 1}")
            } catch (e: CardLoadException) {
                message(e.message ?: t("Couldn't open this page.", "यह पेज नहीं खुला।", "આ પેજ ન ખૂલ્યું."))
            } catch (e: Exception) {
                message(t("Couldn't open this page.", "यह पेज नहीं खुला।", "આ પેજ ન ખૂલ્યું."))
            } finally {
                _busy.value = null
            }
        }
    }

    private suspend fun saveCard(bitmap: Bitmap, fileName: String) {
        val preview = withContext(Dispatchers.IO) {
            CardLoader.saveJpeg(bitmap, store.cardFile)
            CardLoader.loadPreview(store.cardFile)
        }
        val (w, h) = bitmap.width to bitmap.height
        bitmap.recycle()
        fullCard = null
        _preview.value = preview
        val firstCard = _project.value.card == null && !_project.value.namePlaced
        update { p ->
            p.copy(
                card = CardInfo(w, h, fileName, (p.card?.revision ?: 0) + 1),
                // The name keeps its place from the last card; the first card gets a starting spot.
                slots = p.slots.ifEmpty { listOf(TextSlot.defaultName()) },
            )
        }
        if (firstCard) {
            _overlay.value = Overlay.PLACE_NAME
            message(t("Drag the name to where it goes on your card.", "नाम को खींचकर कार्ड पर सही जगह रखें।", "નામને ખેંચીને કાર્ડ પર સાચી જગ્યાએ મૂકો."))
        } else {
            message(t("Card changed. The name kept its place; check it with Place name.", "कार्ड बदला। नाम अपनी जगह पर है; नाम रखें से जाँच लें।", "કાર્ડ બદલાયું. નામ તેની જગ્યાએ છે; નામ મૂકો થી તપાસી લો."))
        }
    }

    fun updateSlot(id: String, transform: (TextSlot) -> TextSlot) = update { p ->
        p.copy(slots = p.slots.map { if (it.id == id) transform(it) else it })
    }

    fun addExtraSlot(label: String, defaultValue: String, kind: SlotKind = SlotKind.EXTRA): String {
        val id = "extra-" + System.currentTimeMillis()
        update { p ->
            val name = p.nameSlot ?: TextSlot.defaultName()
            val slot = name.copy(
                id = id,
                kind = kind,
                label = label.ifBlank { t("Text", "टेक्स्ट", "લખાણ") },
                y = (name.y + 0.06f).coerceAtMost(0.95f),
                width = name.width * 0.6f,
                size = name.size * 0.8f,
                maxLines = 1,
                defaultValue = defaultValue,
            )
            p.copy(slots = p.slots + slot)
        }
        return id
    }

    fun removeSlot(id: String) = update { p ->
        p.copy(slots = p.slots.filter { it.id != id || it.kind == SlotKind.NAME }, guests = p.guests.map { it.copy(cardOverrides = it.cardOverrides - id) })
    }

    // ---------- Guests ----------

    fun loadContacts() {
        if (_contacts.value is ContactsState.Loading) return
        _contacts.value = ContactsState.Loading
        viewModelScope.launch {
            _contacts.value = try {
                withContext(Dispatchers.IO) {
                    val result = Phonebook.read(context)
                    val rows = result.contacts.map { c ->
                        val best = c.bestPhone
                        PickRow("${c.id}", c.name, best.number, Phone.check(best.number).e164, c.whatsapp, c.phones.size - 1)
                    }
                    ContactsState.Loaded(rows, result.whatsappInfoAvailable)
                }
            } catch (e: SecurityException) {
                ContactsState.Failed(t("Amantran needs permission to read your contacts.", "Amantran को आपके कॉन्टैक्ट पढ़ने की अनुमति चाहिए।", "Amantran ને તમારા કોન્ટેક્ટ વાંચવાની પરવાનગી જોઈએ."))
            } catch (e: Exception) {
                ContactsState.Failed(t("Couldn't read your contacts.", "आपके कॉन्टैक्ट नहीं पढ़ पाए।", "તમારા કોન્ટેક્ટ વાંચી ન શકાયા."))
            }
        }
    }

    data class AddResult(val added: Int, val alreadyThere: Int)

    /** Adds guests, skipping numbers already in the list. */
    fun addGuests(rows: List<Triple<String, String, Boolean?>>, source: GuestSource): AddResult {
        val snapshot = _project.value
        val existing = snapshot.guests.mapNotNull { it.e164 }.toMutableSet()
        val fresh = mutableListOf<Guest>()
        var duplicates = 0
        for ((name, phone, onWhatsApp) in rows) {
            val guest = ProjectLogic.makeGuest(name, phone, onWhatsApp, source, snapshot)
            val duplicate = guest.e164 != null && !existing.add(guest.e164)
            // The number exactly as it came in, so a wrong country code or a hidden character can be traced.
            SendLog.add("import", "guest" to guest.id, "from" to source, "raw" to phone, "e164" to guest.e164, "numStatus" to guest.numberStatus, "onWA" to onWhatsApp, "dup" to duplicate)
            if (duplicate) {
                duplicates++
                continue
            }
            fresh += guest
        }
        update { it.copy(guests = it.guests + fresh) }
        if (fresh.isNotEmpty()) refreshWhatsAppNumbers()
        return AddResult(fresh.size, duplicates)
    }

    fun addImportRows(rows: List<ImportRow>): AddResult =
        addGuests(rows.filter { it.name.isNotBlank() || it.phone.isNotBlank() }.map { Triple(it.name, it.phone, null) }, GuestSource.FILE)

    fun importFile(uri: Uri) {
        viewModelScope.launch {
            _busy.value = t("Reading the file…", "फ़ाइल पढ़ रहे हैं…", "ફાઇલ વાંચીએ છીએ…")
            try {
                val rows = withContext(Dispatchers.IO) {
                    val name = CardLoader.displayName(context, uri).lowercase()
                    val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                    when {
                        name.endsWith(".vcf") || text.contains("BEGIN:VCARD", ignoreCase = true) -> Import.vcard(text)
                        name.endsWith(".csv") -> Import.csv(text)
                        else -> Import.pastedList(text)
                    }
                }
                if (rows.isEmpty()) {
                    message(t("No guests found in this file.", "इस फ़ाइल में कोई मेहमान नहीं मिला।", "આ ફાઇલમાં કોઈ મહેમાન ન મળ્યા."))
                } else {
                    reportAdded(addImportRows(rows))
                }
            } catch (e: Exception) {
                message(t("Couldn't read this file. Use a .vcf (contacts) or .csv file.", "यह फ़ाइल नहीं पढ़ पाए। .vcf (कॉन्टैक्ट) या .csv फ़ाइल लें।", "આ ફાઇલ વાંચી ન શકાઈ. .vcf (કોન્ટેક્ટ) કે .csv ફાઇલ વાપરો."))
            } finally {
                _busy.value = null
            }
        }
    }

    fun reportAdded(r: AddResult) {
        val parts = mutableListOf<String>(t("Added ${r.added}", "${r.added} जोड़े", "${r.added} ઉમેર્યા"))
        if (r.alreadyThere > 0) parts += t("${r.alreadyThere} already in the list", "${r.alreadyThere} पहले से सूची में", "${r.alreadyThere} પહેલેથી યાદીમાં")
        message(parts.joinToString(" · "))
    }

    fun updateGuest(id: String, transform: (Guest) -> Guest) = update { p ->
        p.copy(guests = p.guests.map { if (it.id == id) transform(it) else it })
    }

    fun removeGuest(id: String) {
        val before = _project.value
        val index = before.guests.indexOfFirst { it.id == id }
        val guest = before.guests.getOrNull(index) ?: return
        update { p -> p.copy(guests = p.guests.filter { it.id != id }) }
        message(t("Removed ${guest.name.ifBlank { guest.phone }}", "${guest.name.ifBlank { guest.phone }} हटाया", "${guest.name.ifBlank { guest.phone }} કાઢ્યા"), t("Undo", "वापस लें", "પાછું લો")) {
            update { p ->
                if (p.guests.any { it.id == id }) p
                else p.copy(guests = p.guests.toMutableList().apply { add(index.coerceIn(0, size), guest) })
            }
        }
    }

    /** Old builds wrote converted names over the English ones; this puts the English back. */
    fun restoreLatinNames() {
        update { p -> p.copy(guests = p.guests.map { g -> g.latinName?.let { g.copy(name = it, latinName = null) } ?: g }) }
        bumpEdits()
    }

    // ---------- Message, one per language ----------

    /** The host typed or pasted into [lang]'s message box. */
    fun editMessage(lang: Lang, text: String) {
        update { ProjectLogic.editMessage(it, lang, text) }
        // Translations of this message are out of date now; a failed update may work this time.
        _translateErrors.update { e -> e.filterKeys { k -> _project.value.message.of(k).from != lang } }
        scheduleRefresh()
    }

    /** Shows [lang]'s message on the Message step. */
    fun showLanguage(lang: Lang) {
        if (_project.value.message.language != lang) {
            update { it.copy(message = it.message.copy(language = lang)) }
            bumpEdits()
        }
        spellGuestNames(lang)
        ensureTagTranslations()
        refreshStale()
    }

    /** Running translations, by the language being written. */
    private val translations = mutableMapOf<Lang, Job>()

    /** The languages being translated into; their boxes show it and can't be typed in. */
    private val _translating = MutableStateFlow<Set<Lang>>(emptySet())
    val translating: StateFlow<Set<Lang>> = _translating.asStateFlow()

    /** Why the last translation into a language failed, until it's tried again. */
    private val _translateErrors = MutableStateFlow<Map<Lang, String>>(emptyMap())
    val translateErrors: StateFlow<Map<Lang, String>> = _translateErrors.asStateFlow()

    /**
     * Translates [from]'s message into [target], with the values of its tags. A message the
     * host wrote in [target] is replaced only because they asked, and "Undo" puts it back; with
     * [auto] (bringing an out-of-date translation up to date) the host's own text is never touched.
     * A newer request for [target] replaces this one, and the result is dropped if either message
     * changed meanwhile.
     */
    fun translateInto(target: Lang, from: Lang, auto: Boolean = false) {
        val p0 = _project.value
        val before = p0.message.of(target)
        val source = p0.message.of(from).body
        if (source.isBlank() || target == from) return
        if (auto && before.origin == MessageOrigin.EDITED) return
        translations.remove(target)?.cancel()
        _translateErrors.update { it - target }
        _translating.update { it + target }
        // Started only once it's recorded, so a translation that finishes at once still clears up.
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                val known = knownNames(p0)
                val body = Messages.readyMadeIn(source, target) ?: translate(source, from, target, known)
                val values = translateValues(p0, target, known, valuesToTranslate(p0, target))
                val now = _project.value.message
                if (now.of(from).body != source || now.of(target) != before) return@launch
                update { p ->
                    p.copy(
                        message = Messages.withTranslation(p.message, target, from, source, body),
                        tagTranslations = p.tagTranslations + (target to (p.tagTranslations[target].orEmpty() + values.filterKeys { k -> p.tagValues[k] == p0.tagValues[k] })),
                    )
                }
                bumpEdits()
                spellGuestNames(target)
                if (before.origin == MessageOrigin.EDITED && before.body.isNotBlank() && before.body != body) {
                    message(
                        t("Your ${target.english} message was replaced by a translation from ${from.english}.", "आपका ${target.native} संदेश ${from.native} के अनुवाद से बदला गया।", "તમારો ${target.native} સંદેશ ${from.native} ના અનુવાદથી બદલાયો."),
                        t("Undo", "वापस लें", "પાછું લો"),
                    ) {
                        update { p -> p.copy(message = p.message.copy(texts = p.message.texts + (target to before))) }
                        bumpEdits()
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: TranslationCheckFailed) {
                failTranslation(target, t("Couldn't translate this message reliably, so it's unchanged.", "यह संदेश ठीक से अनुवाद नहीं हो पाया, इसलिए नहीं बदला।", "આ સંદેશનો બરાબર અનુવાદ ન થયો, એટલે બદલ્યો નથી."))
            } catch (e: Exception) {
                failTranslation(target, t("Couldn't translate. Check the internet (the first time downloads the language) and try again.", "अनुवाद नहीं हो पाया। इंटरनेट जाँचें (पहली बार भाषा डाउनलोड होती है) और फिर कोशिश करें।", "અનુવાદ ન થયો. ઇન્ટરનેટ તપાસો (પહેલી વાર ભાષા ડાઉનલોડ થાય છે) અને ફરી પ્રયત્ન કરો."))
            } finally {
                if (translations[target] == coroutineContext[Job]) {
                    translations.remove(target)
                    _translating.update { it - target }
                }
            }
        }
        translations[target] = job
        job.start()
    }

    private fun failTranslation(lang: Lang, why: String) {
        _translateErrors.update { it + (lang to why) }
        message(why)
    }

    private var refreshJob: Job? = null

    /** Shortly after the host stops typing, out-of-date translations are made again. */
    private fun scheduleRefresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            delay(REFRESH_AFTER_MS)
            refreshStale()
        }
    }

    /** Remakes translations whose source message changed. The host's own messages are never touched. */
    fun refreshStale() {
        val m = _project.value.message
        Messages.staleLanguages(m)
            .filter { it !in _translating.value && it !in _translateErrors.value }
            .forEach { l -> translateInto(l, m.of(l).from!!, auto = true) }
    }

    /** The host keeps an out-of-date translation as it is; it's their own message now. */
    fun keepTranslation(lang: Lang) {
        translations.remove(lang)?.cancel()
        _translating.update { it - lang }
        _translateErrors.update { it - lang }
        update { it.copy(message = Messages.keep(it.message, lang)) }
    }

    /** Empties [lang]'s message box. "Undo" puts the message back. */
    fun clearMessage(lang: Lang) {
        val before = _project.value.message.of(lang)
        if (before.body.isEmpty()) return
        translations.remove(lang)?.cancel()
        _translating.update { it - lang }
        update { it.copy(message = Messages.clear(it.message, lang)) }
        bumpEdits()
        scheduleRefresh()
        message(t("Message cleared", "संदेश मिटाया गया", "સંદેશ સાફ કર્યો"), t("Undo", "वापस लें", "પાછું લો")) {
            update { p -> p.copy(message = p.message.copy(texts = p.message.texts + (lang to before))) }
            bumpEdits()
        }
    }

    /** Puts the ready-made message back in [lang]; the host's own text can be brought back with "Undo". */
    fun useReadyMade(lang: Lang) {
        val before = _project.value.message.of(lang)
        translations.remove(lang)?.cancel()
        _translating.update { it - lang }
        update { it.copy(message = Messages.reset(it.message, lang)) }
        bumpEdits()
        scheduleRefresh()
        if (before.origin == MessageOrigin.EDITED && before.body.isNotBlank()) {
            message(t("Ready-made message put back", "तैयार संदेश वापस लगाया", "તૈયાર સંદેશ પાછો મૂક્યો"), t("Undo", "वापस लें", "પાછું લો")) {
                update { p -> p.copy(message = p.message.copy(texts = p.message.texts + (lang to before))) }
                bumpEdits()
            }
        }
    }

    /** Tag values that need writing in [target]: typed in another language, and not a calendar date. */
    private fun valuesToTranslate(p: Project, target: Lang): Set<String> = p.tagValues.filter { (k, v) ->
        v.isNotBlank() && !(k == "date" && ProjectLogic.cleanDate(v) != null) && MessageTranslate.languageOf(v, target) != target
    }.keys

    /** The values of [keys] in [target], each translated from what the host typed. */
    private suspend fun translateValues(p: Project, target: Lang, known: Set<String>, keys: Set<String>): Map<String, String> =
        p.tagValues.filterKeys { it in keys }.mapValues { (_, v) ->
            if (target != Lang.EN && MessageTranslate.looksLikeNames(v)) Translit.toScript(v, target)
            else translate(v, MessageTranslate.languageOf(v, target), target, known)
        }

    private var tagJob: Job? = null

    /**
     * Makes sure every language guests get has the host's details (the {tag} values) in its own
     * words, so a Gujarati message doesn't carry an English venue. In the background.
     */
    fun ensureTagTranslations() {
        if (tagJob?.isActive == true) return
        val p0 = _project.value
        val todo = ProjectLogic.checkedLanguages(p0).associateWith { l ->
            valuesToTranslate(p0, l) - p0.tagTranslations[l].orEmpty().keys
        }.filterValues { it.isNotEmpty() }
        if (todo.isEmpty()) return
        tagJob = viewModelScope.launch {
            for ((lang, keys) in todo) {
                val values = try {
                    translateValues(p0, lang, knownNames(p0), keys)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    continue
                }
                update { p ->
                    // Values changed meanwhile are translated again next time.
                    val still = values.filterKeys { k -> p.tagValues[k] == p0.tagValues[k] }
                    p.copy(tagTranslations = p.tagTranslations + (lang to (p.tagTranslations[lang].orEmpty() + still)))
                }
            }
        }
    }

    private suspend fun translate(text: String, from: Lang, to: Lang, known: Set<String>): String =
        if (from == to) text
        else MessageTranslator.translate(text, from, to, known, other = { t, a, b -> OnDeviceTranslator.translate(t, a, b) }) { OnDeviceTranslator.translate(it, from, to) }

    // ---------- Guests' languages ----------

    /** Moves guests to [lang]: they get its message, and their name in its letters. "Undo" moves them back. */
    fun setGuestLanguage(ids: Set<String>, lang: Lang) {
        val before = _project.value.guests.filter { it.id in ids && it.language != lang }.associate { it.id to it.language }
        if (before.isEmpty()) return
        update { p -> p.copy(guests = p.guests.map { if (it.id in before) it.copy(language = lang) else it }) }
        spellGuestNames(lang)
        message(
            t("Moved ${before.size} to ${lang.english}", "${before.size} को ${lang.native} में डाला", "${before.size} ને ${lang.native} માં મૂક્યા"),
            t("Undo", "वापस लें", "પાછું લો"),
        ) {
            update { p -> p.copy(guests = p.guests.map { g -> before[g.id]?.let { g.copy(language = it) } ?: g }) }
        }
    }

    /**
     * The host's own spelling of a guest's name in [lang], used on their card and in their
     * message; null goes back to Amantran's spelling. In English, a name written in English
     * letters is the guest's name itself. The host's spelling is remembered for later events.
     */
    fun setGuestName(id: String, lang: Lang, name: String?) {
        val before = _project.value.guests.firstOrNull { it.id == id } ?: return
        updateGuest(id) { g ->
            val clean = name?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
            if (lang == Lang.EN && MessageTranslate.languageOf(g.name, Lang.EN) == Lang.EN && clean != null && MessageTranslate.languageOf(clean, Lang.EN) == Lang.EN) {
                g.copy(name = clean, nativeNames = g.nativeNames - Lang.EN, spelledNames = if (clean == g.name) g.spelledNames else emptyMap())
            } else {
                g.copy(nativeNames = if (clean == null) g.nativeNames - lang else g.nativeNames + (lang to clean))
            }
        }
        _project.value.guests.firstOrNull { it.id == id }?.let { rememberCorrections(before, it) }
    }

    /** Saves the host's changes to a guest from the Names step; their spellings of the name are remembered for later events. */
    fun saveEditedGuest(id: String, edited: Guest) {
        val before = _project.value.guests.firstOrNull { it.id == id } ?: return
        // A new name is spelled again; until then the rules spell it.
        val after = edited.copy(reviewed = true, spelledNames = if (edited.name == before.name) edited.spelledNames else emptyMap())
        updateGuest(id) { after }
        rememberCorrections(before, after)
    }

    /**
     * The host changed [before] into [after]: keeps their new Gujarati or Hindi spelling of the
     * name for every later event (NameMemory), forgets one they took back, and spells the guests'
     * names again so the others get what was learnt.
     */
    private fun rememberCorrections(before: Guest, after: Guest) {
        val changed = listOf(Lang.GU, Lang.HI).filter { before.nativeNames[it] != after.nativeNames[it] }
        if (changed.isEmpty() && before.name == after.name) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (l in changed) {
                    before.nativeNames[l]?.takeIf { it.isNotBlank() && ProjectLogic.inEnglishLetters(before.name) }
                        ?.let { nameMemory.forgetHost(l, before.name, it) }
                    after.nativeNames[l]?.takeIf { it.isNotBlank() && ProjectLogic.inEnglishLetters(after.name) }
                        ?.let { nameMemory.rememberHost(l, after.name, it) }
                }
                nameMemory.save()
            }
            ProjectLogic.languagesInUse(_project.value).forEach { spellGuestNames(it) }
        }
    }

    /**
     * Spells every guest's name in [lang]'s letters for their card and message (NameSpeller): the
     * host's corrections from any event, Amantran's word list, then IndicXlit, all on the phone.
     * In the background; until then, and if the model can't run, the spelling rules spell names.
     * The phone's translator (ML Kit) is never used for names.
     */
    fun spellGuestNames(lang: Lang) {
        if (lang == Lang.EN) return
        viewModelScope.launch {
            spellLock.withLock {
                val names = _project.value.guests.map { it.name }.filter { it.isNotBlank() && ProjectLogic.inEnglishLetters(it) }.distinct()
                if (names.isEmpty()) return@withLock
                val spelled = withContext(Dispatchers.Default) {
                    NameSpeller(nameMemory, ::spellWithModel).spell(names, lang).also { withContext(Dispatchers.IO) { nameMemory.save() } }
                }
                // Only guests whose spelling changed; a name changed meanwhile is spelled next time.
                fun changed(g: Guest) = spelled[g.name]?.let { it != g.spelledNames[lang] } == true
                if (_project.value.guests.none(::changed)) return@withLock
                update { p -> p.copy(guests = p.guests.map { g -> if (changed(g)) g.copy(spelledNames = g.spelledNames + (lang to spelled.getValue(g.name)!!)) else g }) }
            }
        }
    }

    /** IndicXlit's spelling of each of [words], with the model opened for this batch only. */
    private fun spellWithModel(words: List<String>, lang: Lang): Map<String, String> {
        if (xlitBroken) return emptyMap()
        return try {
            IndicXlit.spellAll({ IndicXlit.fromAssets(app) }, words, lang)
        } catch (e: Throwable) {
            // Its native code won't load on this phone: don't try again until the app restarts.
            if (e is LinkageError) xlitBroken = true
            emptyMap()
        }
    }

    /** Every word of the guests' names, so a guest called "Dad" isn't translated as a word. */
    private fun knownNames(p: Project): Set<String> =
        p.guests.flatMap { it.name.split(Regex("[^A-Za-z]+")) }.map { it.lowercase() }
            .filter { it.length > 1 && it !in MessageTranslate.NOT_NAMES }.toSet()

    // ---------- Sending ----------

    private suspend fun fullCardBitmap(): Bitmap? = cardLock.withLock {
        val revision = _project.value.card?.revision ?: return null
        fullCard?.takeIf { it.first == revision }?.second?.let { return it }
        val bitmap = withContext(Dispatchers.IO) { CardLoader.loadFull(store.cardFile) } ?: return null
        fullCard = revision to bitmap
        bitmap
    }

    fun texts(project: Project, guest: Guest?, sampleName: String = SAMPLE_NAME): Map<String, String> =
        ProjectLogic.slotsFor(project, guest).associate { it.id to ProjectLogic.slotText(project, it, guest, sampleName) }

    /** Draws one guest's card at full size and saves it for WhatsApp. */
    suspend fun prepareCard(guest: Guest): File? {
        _busy.value = t("Preparing ${guest.name.ifBlank { "the" }}'s card…", "${guest.name} का कार्ड तैयार हो रहा है…", "${guest.name} નું કાર્ડ તૈયાર થાય છે…")
        return try {
            val card = fullCardBitmap() ?: run {
                message(t("The card picture is missing. Choose your card again on the Card step.", "कार्ड की तस्वीर नहीं मिली। कार्ड चरण में फिर से कार्ड चुनें।", "કાર્ડનો ફોટો મળતો નથી. કાર્ડ પગલામાં ફરીથી કાર્ડ પસંદ કરો."))
                return null
            }
            val p = _project.value
            withContext(Dispatchers.Default) {
                val drawn = CardPainter.render(context, card, ProjectLogic.slotsFor(p, guest), texts(p, guest))
                try {
                    WhatsApp.writeCard(context, drawn)
                } finally {
                    drawn.recycle()
                }
            }
        } catch (e: OutOfMemoryError) {
            message(t("Not enough memory to draw the card. Close other apps and try again.", "कार्ड बनाने के लिए मेमोरी कम है। दूसरे ऐप बंद करके फिर कोशिश करें।", "કાર્ડ બનાવવા મેમરી ઓછી છે. બીજી એપ બંધ કરીને ફરી પ્રયત્ન કરો."))
            null
        } catch (e: Exception) {
            message(t("Couldn't prepare the card.", "कार्ड तैयार नहीं हो पाया।", "કાર્ડ તૈયાર ન થઈ શક્યું."))
            null
        } finally {
            _busy.value = null
        }
    }

    /** A small picture of a guest's card for the screen. */
    suspend fun guestPreview(guest: Guest?): Bitmap? {
        val base = _preview.value ?: return null
        val p = _project.value
        return withContext(Dispatchers.Default) {
            try {
                CardPainter.render(context, base, ProjectLogic.slotsFor(p, guest), texts(p, guest))
            } catch (_: Throwable) {
                null
            }
        }
    }

    // ---------- Sending, with confirmation and the Next-guest bubble ----------

    /** A guest to ask "Did it send?" about, shown when the host comes back to Amantran. */
    private val _confirm = MutableStateFlow<String?>(null)
    val confirm: StateFlow<String?> = _confirm.asStateFlow()

    /** The guest whose WhatsApp chat is open; saved straight away, in case Amantran is closed. */
    private fun setAwaiting(id: String?) {
        if (_project.value.awaitingConfirm == id) return
        update { it.copy(awaitingConfirm = id) }
        saveNow()
    }

    private val awaiting: String? get() = _project.value.awaitingConfirm

    /** The next guest still to send to, in list order. */
    fun nextToSend(p: Project = _project.value, skip: String? = null): Guest? = SendQueue.nextToSend(p, skip)

    /** The guest shown on the floating panel, for Previous and Next. */
    private var panelGuest: String? = null

    /** The pending open from the panel; a newer tap replaces it. */
    private var panelOpen: Job? = null

    /** When WhatsApp was last asked to open a chat, so the next one waits until it's settled. */
    private var lastLaunchAt = 0L

    private fun neighbour(id: String?, step: Int): Guest? = SendQueue.neighbour(_project.value, id, step)

    /**
     * Draws the guest's card and opens their WhatsApp chat with it. [launcher] is the screen when
     * sending from Amantran, or the app itself when the bubble sends from inside WhatsApp.
     */
    suspend fun openWhatsApp(launcher: android.content.Context, guest: Guest, direct: Boolean = true, trigger: String = "screen"): Boolean {
        panelGuest = guest.id
        val started = System.currentTimeMillis()
        SendLog.add("open", "trigger" to trigger, "direct" to direct, *describe(_project.value, guest))
        val file = prepareCard(guest)
        if (file == null) {
            SendLog.add("open.noCard", "guest" to guest.id)
            return false
        }
        // Asking WhatsApp for a new chat while it's still opening the last one makes it show its
        // contact search, so launches are kept at least this far apart.
        val wait = lastLaunchAt + LAUNCH_GAP_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        // The host moved on to another guest while this card was being drawn.
        if (panelGuest != guest.id) {
            SendLog.add("open.dropped", "guest" to guest.id, "panelNow" to panelGuest)
            return false
        }
        val p = _project.value
        val g = p.guests.firstOrNull { it.id == guest.id } ?: guest
        SendLog.add("open.go", "guest" to g.id, "cardMs" to (System.currentTimeMillis() - started - maxOf(wait, 0L)), "gapWaitMs" to maxOf(wait, 0L), "sinceLastMs" to if (lastLaunchAt > 0) System.currentTimeMillis() - lastLaunchAt else null)
        val result = WhatsApp.share(launcher, file, ProjectLogic.messageFor(p, g), if (direct) g.e164 else null, p.whatsappPackage)
        lastLaunchAt = System.currentTimeMillis()
        if (result is WhatsApp.Result.Failed) {
            message(result.message)
            // The chat couldn't open: the guest is listed under Failed until it's sent another way.
            if (g.sendStatus != SendStatus.SENT) setSendStatus(g.id, SendStatus.FAILED)
            if (NextGuestBubble.isShowing) {
                NextGuestBubble.show(app, NextGuestBubble.State.Error(result.message, neighbour(g.id, -1) != null, neighbour(g.id, 1) != null), bubbleActions)
            }
            return false
        }
        setAwaiting(g.id)
        if (NextGuestBubble.canShow(app)) {
            showWaiting(g.id, ready = false)
            // Sent and Skip come alive once the chat has had a moment to open.
            viewModelScope.launch {
                delay(SENT_GUARD_MS)
                if (awaiting == g.id && panelGuest == g.id && NextGuestBubble.isShowing) showWaiting(g.id)
            }
        }
        return true
    }

    /** True for a tap on Sent or Skip that comes too soon after a chat opened to be real. */
    private fun tooSoonAfterOpen(): Boolean = lastLaunchAt > 0 && System.currentTimeMillis() - lastLaunchAt < SENT_GUARD_MS

    private fun showWaiting(id: String, ready: Boolean = true) {
        val p = _project.value
        val g = p.guests.firstOrNull { it.id == id } ?: return
        NextGuestBubble.show(
            app,
            NextGuestBubble.State.Waiting(
                g.name, SendQueue.remaining(p), SendQueue.total(p),
                neighbour(g.id, -1) != null, neighbour(g.id, 1) != null, g.sendStatus == SendStatus.SENT,
                ready = ready,
            ),
            bubbleActions,
        )
    }

    /** Records the host's answer for the guest whose chat was opened. */
    fun confirmSent(id: String, sent: Boolean) {
        if (sent) setSendStatus(id, SendStatus.SENT)
        if (awaiting == id) setAwaiting(null)
        if (_confirm.value == id) _confirm.value = null
    }

    /** Called when Amantran comes back to the front, e.g. after WhatsApp. */
    fun onResumed() {
        SendLog.add("app.front", "awaiting" to awaiting, "panelGuest" to panelGuest, "panelShown" to NextGuestBubble.isShowing)
        NextGuestBubble.hide(app)
        askAboutAwaiting()
    }

    /** A guest as the send log records them. */
    private fun describe(p: Project, g: Guest): Array<Pair<String, Any?>> {
        val route = SendQueue.route(p)
        val now = p.guests.firstOrNull { it.id == g.id } ?: g
        return arrayOf(
            "guest" to now.id,
            "pos" to "${route.indexOfFirst { it.id == now.id } + 1}/${route.size}",
            "name" to now.name,
            "phone" to now.phone,
            "e164" to now.e164,
            "numStatus" to now.numberStatus,
            "onWA" to now.onWhatsApp,
            "from" to now.source,
            "status" to now.sendStatus,
            "lang" to now.language.code,
            "pkg" to p.whatsappPackage,
        )
    }

    /** Asks "Did it send?" about the guest whose chat was opened, until the host answers. */
    private fun askAboutAwaiting() {
        val id = awaiting ?: return
        if (_project.value.guests.any { it.id == id && it.sendStatus != SendStatus.SENT }) _confirm.value = id else setAwaiting(null)
    }

    private fun sendNextFromBubble(after: String?, trigger: String) {
        val p = _project.value
        val next = SendQueue.nextWaiting(p, after)
        if (next == null) {
            SendLog.add("panel.end", "after" to after, "remaining" to SendQueue.remaining(p), "allSent" to SendQueue.allSent(p))
            panelGuest = after
            // "All sent" only when every guest really has their card; skipped ones can still be
            // reached with Previous and Next.
            val state = if (SendQueue.allSent(p)) NextGuestBubble.State.Done(SendQueue.total(p))
            else NextGuestBubble.State.Remaining(
                SendQueue.remaining(p), SendQueue.total(p),
                skipped = SendQueue.route(p).count { it.sendStatus == SendStatus.SKIPPED },
                failed = SendQueue.route(p).count { it.sendStatus == SendStatus.FAILED || it.sendStatus == SendStatus.NOT_ON_WHATSAPP },
                hasPrevious = neighbour(after, -1) != null,
                hasNext = neighbour(after, 1) != null,
            )
            NextGuestBubble.show(app, state, bubbleActions)
            return
        }
        openFromBubble(next, trigger)
    }

    /**
     * Opens a guest's chat from the panel. Quick taps on Previous or Next only move through the
     * list; the chat opens once the host stops on a guest, so WhatsApp gets one request at a time.
     */
    private fun openFromBubble(guest: Guest, trigger: String) {
        panelGuest = guest.id
        setAwaiting(null)
        NextGuestBubble.show(
            app,
            NextGuestBubble.State.Preparing(guest.name, neighbour(guest.id, -1) != null, neighbour(guest.id, 1) != null),
            bubbleActions,
        )
        if (panelOpen?.isActive == true) SendLog.add("open.cancelled", "for" to panelOpenFor, "by" to guest.id)
        panelOpen?.cancel()
        panelOpenFor = guest.id
        panelOpen = viewModelScope.launch {
            delay(TAP_SETTLE_MS)
            openWhatsApp(app, guest, trigger = "panel.$trigger")
        }
    }

    /** The guest the pending open from the panel is for, for the send log. */
    private var panelOpenFor: String? = null

    /** What the panel showed when a button was tapped, for the send log. */
    private fun logTap(button: String, moveTo: Guest? = null) {
        SendLog.add(
            "panel.$button",
            "panelGuest" to panelGuest,
            "awaiting" to awaiting,
            "moveTo" to moveTo?.id,
            "sinceOpenMs" to if (lastLaunchAt > 0) System.currentTimeMillis() - lastLaunchAt else null,
            "openPending" to (panelOpen?.isActive == true),
        )
    }

    private val bubbleActions: NextGuestBubble.Actions = object : NextGuestBubble.Actions {
        override fun sent() {
            if (tooSoonAfterOpen()) {
                logTap("sent.ignored")
                return
            }
            val id = awaiting ?: panelGuest
            logTap("sent")
            if (id != null) confirmSent(id, sent = true)
            sendNextFromBubble(id, "sent")
        }

        override fun skip() {
            if (tooSoonAfterOpen()) {
                logTap("skip.ignored")
                return
            }
            val id = awaiting ?: panelGuest
            logTap("skip")
            if (id != null) {
                if (_project.value.guests.any { it.id == id && it.sendStatus != SendStatus.SENT }) setSendStatus(id, SendStatus.SKIPPED)
                setAwaiting(null)
            }
            sendNextFromBubble(id, "skip")
        }

        // Previous and Next only move between guests not sent yet; they don't change anyone's status.
        override fun previous() {
            val to = neighbour(panelGuest, -1)
            logTap("previous", to)
            to?.let { openFromBubble(it, "previous") }
        }

        override fun next() {
            val to = neighbour(panelGuest, 1)
            logTap("next", to)
            to?.let { openFromBubble(it, "next") }
        }

        override fun openApp() {
            NextGuestBubble.hide(app)
            app.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                app.startActivity(it)
            }
        }
    }

    /** Sets a guest's status and saves straight away, so it survives Amantran being closed. */
    fun setSendStatus(id: String, status: SendStatus) {
        updateGuest(id) { it.copy(sendStatus = status, sentAt = if (status == SendStatus.SENT) System.currentTimeMillis() else null) }
        saveNow()
    }

    /** Marks these guests as not sent, so they can be sent again. */
    fun resend(ids: Set<String>) {
        if (ids.isEmpty()) return
        update { p -> p.copy(guests = p.guests.map { if (it.id in ids) it.copy(sendStatus = SendStatus.PENDING, sentAt = null) else it }) }
        saveNow()
        message(t("${ids.size} marked as not sent", "${ids.size} को न भेजा हुआ माना", "${ids.size} ને ન મોકલેલા ગણ્યા"))
    }

    /** Marks every guest as not sent. */
    fun resetAll() {
        update { p -> p.copy(guests = p.guests.map { it.copy(sendStatus = SendStatus.PENDING, sentAt = null) }, awaitingConfirm = null) }
        _confirm.value = null
        saveNow()
        message(t("Everyone is marked as not sent", "सबको न भेजा हुआ माना", "બધાને ન મોકલેલા ગણ્યા"))
    }

    // ---------- Edits for one guest (never change the template) ----------

    fun setCardText(guestId: String, slotId: String, text: String?) = updateGuest(guestId) { g ->
        g.copy(cardOverrides = if (text == null) g.cardOverrides - slotId else g.cardOverrides + (slotId to text))
    }

    fun setMessageOverride(guestId: String, text: String?) = updateGuest(guestId) { it.copy(messageOverride = text) }

    // ---------- Message tags ----------

    /** The host typed a tag's value: it's the new original, so its old translations are dropped. */
    fun setTagValue(key: String, value: String) {
        update { p -> p.copy(tagValues = p.tagValues + (key to value), tagTranslations = p.tagTranslations.mapValues { (_, m) -> m - key }) }
        ensureTagTranslations()
    }

    fun sendTestCard(number: String, onReady: (File, String?) -> Unit) {
        settings.ownNumber = number
        val check = Phone.check(number)
        viewModelScope.launch {
            val p = _project.value
            val sample = ProjectLogic.makeGuest("Shri Rameshbhai Patel", number, true, GuestSource.MANUAL, p)
            val file = prepareCard(sample) ?: return@launch
            onReady(file, check.e164)
        }
    }
}

/** How long the panel waits after a tap before opening, so quick taps collapse into one. */
private const val TAP_SETTLE_MS = 450L

/** The least time between two chats being opened in WhatsApp. */
private const val LAUNCH_GAP_MS = 1500L

/** How long after a chat opens before the panel's Sent and Skip count. */
private const val SENT_GUARD_MS = 1500L

/** How long after the host stops typing out-of-date translations are made again. */
private const val REFRESH_AFTER_MS = 1200L
