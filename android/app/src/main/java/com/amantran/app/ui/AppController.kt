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
import com.amantran.app.logic.MessageVersions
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
import com.amantran.app.platform.Phonebook
import com.amantran.app.platform.NextGuestBubble
import com.amantran.app.platform.OnDeviceTranslator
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

    /** The guest whose WhatsApp chat was opened; marked sent when the host comes back. */
    private var awaitingReturn: String? = null

    private var fullCard: Pair<Long, Bitmap>? = null
    private val cardLock = Mutex()
    private var saveJob: Job? = null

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
            _project.value = loaded
            _preview.value = preview
            if (!settings.onboarded) _overlay.value = Overlay.WELCOME
            _loaded.value = true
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
            store.save(_project.value)
        }
    }

    /** Saves straight away, e.g. when the app goes to the background. */
    fun saveNow() {
        if (!_loaded.value) return
        saveJob?.cancel()
        val snapshot = _project.value
        viewModelScope.launch(Dispatchers.IO) { store.save(snapshot) }
    }

    fun goTo(step: Step) = update { it.copy(step = step) }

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
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.clear() }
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
            if (guest.e164 != null && !existing.add(guest.e164)) {
                duplicates++
                continue
            }
            fresh += guest
        }
        update { it.copy(guests = it.guests + fresh) }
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

    /**
     * Writes every guest's name in Gujarati or Hindi letters with the free on-phone translator, for
     * messages in that language. Names the host already wrote in that script are kept.
     */
    /** Old builds wrote converted names over the English ones; this puts the English back. */
    fun restoreLatinNames() {
        update { p -> p.copy(guests = p.guests.map { g -> g.latinName?.let { g.copy(name = it, latinName = null) } ?: g }) }
        bumpEdits()
    }

    /** The host typed or pasted into the message box (see [ProjectLogic.editMessage]). */
    fun editMessage(text: String) = update { ProjectLogic.editMessage(it, text) }

    /**
     * Shows the message in [lang] when no translating is needed: the host's original in its own
     * language, or a translation made before. False when it has to be translated first.
     */
    fun showStoredLanguage(lang: Lang): Boolean {
        val shown = ProjectLogic.storedVersion(_project.value, lang) ?: return false
        update { shown }
        bumpEdits()
        spellGuestNames(lang)
        return true
    }

    /**
     * The host is leaving a translation they changed: their text is a new message (the translations
     * of the old one are dropped) or a correction of the translation (the original stays).
     */
    fun settleMessage(newMessage: Boolean) = update { p ->
        p.copy(message = if (newMessage) MessageVersions.asNewMessage(p.message) else MessageVersions.asCorrection(p.message))
    }

    /** Replaces the host's message with the ready-made one in [lang]. */
    fun useReadyMade(lang: Lang) {
        update { ProjectLogic.readyMade(it, lang) }
        bumpEdits()
        spellGuestNames(lang)
    }

    /**
     * Translates the host's original message (and the values of its tags) into [target] and keeps
     * the translation, so switching back and forth never translates a translation. The original
     * itself is never changed. A translation that fails its checks isn't shown.
     */
    fun translateMessage(target: Lang) {
        val p0 = _project.value
        val m = p0.message
        val source = m.original ?: m.body
        val from = if (m.original != null) m.originalLanguage else MessageTranslate.languageOf(source, m.language)
        val own = if (m.original != null) m else MessageVersions.own(source, from)
        // Only the latest language tapped counts: an earlier translation still running is dropped.
        translation?.cancel()
        _translating.value = target
        translation = viewModelScope.launch {
            try {
                val known = knownNames(p0)
                val body = if (from == target) source else translate(source, from, target, known)
                val values = translateValues(p0, target, known)
                // The message was changed meanwhile: this translation is of the old one.
                if (_project.value.message != m) return@launch
                update { p ->
                    p.copy(
                        message = if (target == from) own.copy(language = target, body = source) else MessageVersions.withTranslation(own, target, body),
                        tagTranslations = p.tagTranslations + (target to values),
                    )
                }
                bumpEdits()
                spellGuestNames(target)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: TranslationCheckFailed) {
                message(t("Couldn't translate this message reliably, so it's unchanged.", "यह संदेश ठीक से अनुवाद नहीं हो पाया, इसलिए नहीं बदला।", "આ સંદેશનો બરાબર અનુવાદ ન થયો, એટલે બદલ્યો નથી."))
            } catch (e: Exception) {
                message(t("Couldn't translate. Check the internet (the first time downloads the language) and try again.", "अनुवाद नहीं हो पाया। इंटरनेट जाँचें (पहली बार भाषा डाउनलोड होती है) और फिर कोशिश करें।", "અનુવાદ ન થયો. ઇન્ટરનેટ તપાસો (પહેલી વાર ભાષા ડાઉનલોડ થાય છે) અને ફરી પ્રયત્ન કરો."))
            } finally {
                if (translation == coroutineContext[Job]) _translating.value = null
            }
        }
    }

    private var translation: Job? = null

    /** The language the message is being translated into, or null. The message box shows it. */
    private val _translating = MutableStateFlow<Lang?>(null)
    val translating: StateFlow<Lang?> = _translating.asStateFlow()

    /**
     * The host tapped a language: an empty box just switches, a ready-made message becomes that
     * language's ready-made one, and the host's own message is shown as stored or translated.
     */
    fun switchMessageLanguage(lang: Lang) {
        val m = _project.value.message
        if (lang == (_translating.value ?: m.language)) return
        when (val s = MessageVersions.switchTo(m, lang)) {
            is MessageVersions.Switch.Show -> {
                translation?.cancel()
                _translating.value = null
                update { it.copy(message = s.message) }
                bumpEdits()
                spellGuestNames(lang)
            }
            MessageVersions.Switch.Translate -> translateMessage(lang)
        }
    }

    /** Empties the message box; its original goes too. "Undo" puts everything back. */
    fun clearMessage() {
        val before = _project.value.message
        if (before.body.isEmpty()) return
        translation?.cancel()
        _translating.value = null
        update { it.copy(message = MessageVersions.own("", before.language)) }
        bumpEdits()
        message(t("Message cleared", "संदेश मिटाया गया", "સંદેશ સાફ કર્યો"), t("Undo", "वापस लें", "પાછું લો")) {
            update { it.copy(message = before) }
            bumpEdits()
        }
    }

    /** The tag values in [target], each translated from what the host typed. */
    private suspend fun translateValues(p: Project, target: Lang, known: Set<String>): Map<String, String> =
        p.tagValues.filter { (k, v) ->
            v.isNotBlank() && !(k == "date" && ProjectLogic.cleanDate(v) != null) && MessageTranslate.languageOf(v, target) != target
        }.mapValues { (_, v) ->
            if (target != Lang.EN && MessageTranslate.looksLikeNames(v)) Translit.toScript(v, target)
            else translate(v, MessageTranslate.languageOf(v, target), target, known)
        }

    private suspend fun translate(text: String, from: Lang, to: Lang, known: Set<String>): String =
        MessageTranslator.translate(text, from, to, known, other = { t, a, b -> OnDeviceTranslator.translate(t, a, b) }) { OnDeviceTranslator.translate(it, from, to) }

    /**
     * One guest's message in [target], for their edit screen, made from [source] (the text as the
     * host last wrote it there, never a translation of it). An unchanged message is rebuilt from
     * the original template in that language. [onDone] gets the text, or null and why it failed.
     */
    fun translateGuestMessage(guest: Guest, source: String, target: Lang, onDone: (String?, String?) -> Unit) {
        viewModelScope.launch {
            val shown0 = _project.value
            // A message written over a translation is translated itself, not the one it replaced.
            val p = when (MessageVersions.change(shown0.message)) {
                MessageVersions.Change.NEW_MESSAGE, MessageVersions.Change.UNCLEAR -> shown0.copy(message = MessageVersions.asNewMessage(shown0.message))
                else -> shown0
            }
            val known = knownNames(p)
            try {
                val out = if (source == ProjectLogic.templateMessageFor(p, guest)) {
                    val shown = ProjectLogic.storedVersion(p, target) ?: run {
                        val m = p.message
                        val original = m.original ?: m.body
                        val from = if (m.original != null) m.originalLanguage else MessageTranslate.languageOf(original, m.language)
                        val body = if (from == target) original else translate(original, from, target, known)
                        p.copy(message = m.copy(language = target, body = body))
                    }
                    val values = p.tagTranslations[target] ?: translateValues(p, target, known)
                    ProjectLogic.templateMessageFor(shown.copy(tagTranslations = p.tagTranslations + (target to values)), guest)
                } else {
                    val from = MessageTranslate.languageOf(source, target)
                    if (from == target) source else translate(source, from, target, known)
                }
                onDone(out, null)
            } catch (e: TranslationCheckFailed) {
                onDone(null, e.message)
            } catch (e: Exception) {
                onDone(null, null)
            }
        }
    }

    /**
     * Asks the phone's translator how it spells each guest's name in [lang] and keeps the spellings
     * that are the same name (it writes "Aakash" as "आकाश" where the rules give "आकश"). In the
     * background; until then, and if there's no translator yet, the rules' spelling is used.
     */
    fun spellGuestNames(lang: Lang) {
        if (lang == Lang.EN) return
        val todo = _project.value.guests.filter { it.name.isNotBlank() && it.spelledNames[lang] == null && it.nativeNames[lang].isNullOrBlank() }
        if (todo.isEmpty()) return
        viewModelScope.launch {
            val spelled = try {
                OnDeviceTranslator.translate(todo.map { it.name }, Lang.EN, lang)
            } catch (_: Exception) {
                return@launch
            }
            val keep = todo.indices.associate { i -> todo[i].id to spelled[i].trim().takeIf { ProjectLogic.goodSpelling(todo[i].name, it, lang) } }
            update { p ->
                p.copy(guests = p.guests.map { g ->
                    // "" remembers that the rules' spelling is better, so it isn't asked again.
                    if (g.id in keep) g.copy(spelledNames = g.spelledNames + (lang to keep[g.id].orEmpty())) else g
                })
            }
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


    /** The guest whose WhatsApp chat is open; they only count as sent once the host confirms. */
    private var awaiting: String? = null

    /** A guest to ask "Did it send?" about, shown when the host comes back to Amantran. */
    private val _confirm = MutableStateFlow<String?>(null)
    val confirm: StateFlow<String?> = _confirm.asStateFlow()

    private fun sendable(p: Project, g: Guest) = ProjectLogic.guestIssues(g, p.guests).none { it in ProjectLogic.BLOCKING }

    /** The next guest still to send to, in list order. */
    fun nextToSend(p: Project = _project.value, skip: String? = null): Guest? =
        p.guests.firstOrNull { it.id != skip && it.sendStatus == SendStatus.PENDING && sendable(p, it) }

    /** The guest shown on the floating panel, for Previous and Next. */
    private var panelGuest: String? = null

    /** The pending open from the panel; a newer tap replaces it. */
    private var panelOpen: Job? = null

    /** When WhatsApp was last asked to open a chat, so the next one waits until it's settled. */
    private var lastLaunchAt = 0L

    /** Guests the panel can move between, in list order. */
    private fun route(p: Project = _project.value) = p.guests.filter { sendable(p, it) }

    private fun neighbour(id: String?, step: Int): Guest? {
        val list = route()
        val i = list.indexOfFirst { it.id == id }
        return if (i < 0) null else list.getOrNull(i + step)
    }

    /** The first guest still waiting after [after] in list order, else the first one waiting. */
    private fun nextWaiting(after: String?): Guest? {
        val list = route().filter { it.sendStatus == SendStatus.PENDING || it.id == after }
        val i = list.indexOfFirst { it.id == after }
        return list.drop(i + 1).firstOrNull { it.id != after } ?: list.firstOrNull { it.id != after }
    }

    private fun progress(): Pair<Int, Int> {
        val p = _project.value
        return p.guests.count { it.sendStatus == SendStatus.SENT } to p.guests.size
    }

    /**
     * Draws the guest's card and opens their WhatsApp chat with it. [launcher] is the screen when
     * sending from Amantran, or the app itself when the bubble sends from inside WhatsApp.
     */
    suspend fun openWhatsApp(launcher: android.content.Context, guest: Guest, direct: Boolean = true): Boolean {
        panelGuest = guest.id
        val file = prepareCard(guest) ?: return false
        // Asking WhatsApp for a new chat while it's still opening the last one makes it show its
        // contact search, so launches are kept at least this far apart.
        val wait = lastLaunchAt + LAUNCH_GAP_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        // The host moved on to another guest while this card was being drawn.
        if (panelGuest != guest.id) return false
        val p = _project.value
        val result = WhatsApp.share(launcher, file, ProjectLogic.messageFor(p, guest), if (direct) guest.e164 else null, p.whatsappPackage)
        lastLaunchAt = System.currentTimeMillis()
        if (result is WhatsApp.Result.Failed) {
            message(result.message)
            // The chat couldn't open: the guest is listed under Failed until it's sent another way.
            if (guest.sendStatus != SendStatus.SENT) setSendStatus(guest.id, SendStatus.FAILED)
            if (NextGuestBubble.isShowing) {
                NextGuestBubble.show(app, NextGuestBubble.State.Error(result.message, neighbour(guest.id, -1) != null, neighbour(guest.id, 1) != null), bubbleActions)
            }
            return false
        }
        awaiting = guest.id
        if (NextGuestBubble.canShow(app)) {
            val (sent, total) = progress()
            val g = _project.value.guests.firstOrNull { it.id == guest.id } ?: guest
            NextGuestBubble.show(
                app,
                NextGuestBubble.State.Waiting(g.name, sent, total, neighbour(g.id, -1) != null, neighbour(g.id, 1) != null, g.sendStatus == SendStatus.SENT),
                bubbleActions,
            )
        }
        return true
    }

    /** Records the host's answer for the guest whose chat was opened. */
    fun confirmSent(id: String, sent: Boolean) {
        if (sent) setSendStatus(id, SendStatus.SENT)
        if (awaiting == id) awaiting = null
        if (_confirm.value == id) _confirm.value = null
    }

    /** Called when Amantran comes back to the front, e.g. after WhatsApp. */
    fun onResumed() {
        NextGuestBubble.hide(app)
        awaiting?.let { id ->
            awaiting = null
            if (_project.value.guests.any { it.id == id && it.sendStatus != SendStatus.SENT }) _confirm.value = id
        }
    }

    private fun sendNextFromBubble(after: String?) {
        val next = nextWaiting(after)
        if (next == null) {
            val (sent, total) = progress()
            val left = route()
            // "All done" only when every guest really has their card.
            val state = if (left.all { it.sendStatus == SendStatus.SENT }) NextGuestBubble.State.Done(sent, total)
            else NextGuestBubble.State.Remaining(
                sent, total,
                skipped = left.count { it.sendStatus == SendStatus.SKIPPED },
                failed = left.count { it.sendStatus == SendStatus.FAILED || it.sendStatus == SendStatus.NOT_ON_WHATSAPP },
            )
            NextGuestBubble.show(app, state, bubbleActions)
            return
        }
        openFromBubble(next)
    }

    /**
     * Opens a guest's chat from the panel. Quick taps on Previous or Next only move through the
     * list; the chat opens once the host stops on a guest, so WhatsApp gets one request at a time.
     */
    private fun openFromBubble(guest: Guest) {
        panelGuest = guest.id
        awaiting = null
        NextGuestBubble.show(
            app,
            NextGuestBubble.State.Preparing(guest.name, neighbour(guest.id, -1) != null, neighbour(guest.id, 1) != null),
            bubbleActions,
        )
        panelOpen?.cancel()
        panelOpen = viewModelScope.launch {
            delay(TAP_SETTLE_MS)
            openWhatsApp(app, guest)
        }
    }

    private val bubbleActions: NextGuestBubble.Actions = object : NextGuestBubble.Actions {
        override fun sent() {
            val id = awaiting ?: panelGuest
            if (id != null) confirmSent(id, sent = true)
            sendNextFromBubble(id)
        }

        override fun skip() {
            val id = awaiting ?: panelGuest
            if (id != null) {
                if (_project.value.guests.any { it.id == id && it.sendStatus != SendStatus.SENT }) setSendStatus(id, SendStatus.SKIPPED)
                awaiting = null
            }
            sendNextFromBubble(id)
        }

        // Previous and Next only move between guests; they don't change anyone's status.
        override fun previous() {
            neighbour(panelGuest, -1)?.let { openFromBubble(it) }
        }

        override fun next() {
            neighbour(panelGuest, 1)?.let { openFromBubble(it) }
        }

        override fun openApp() {
            NextGuestBubble.hide(app)
            app.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                app.startActivity(it)
            }
        }
    }

    fun setSendStatus(id: String, status: SendStatus) = updateGuest(id) {
        it.copy(sendStatus = status, sentAt = if (status == SendStatus.SENT) System.currentTimeMillis() else null)
    }

    // ---------- Edits for one guest (never change the template) ----------

    fun setCardText(guestId: String, slotId: String, text: String?) = updateGuest(guestId) { g ->
        g.copy(cardOverrides = if (text == null) g.cardOverrides - slotId else g.cardOverrides + (slotId to text))
    }

    fun setMessageOverride(guestId: String, text: String?) = updateGuest(guestId) { it.copy(messageOverride = text) }

    // ---------- Message tags ----------

    /** The host typed a tag's value: it's the new original, so its old translations are dropped. */
    fun setTagValue(key: String, value: String) = update { p ->
        p.copy(tagValues = p.tagValues + (key to value), tagTranslations = p.tagTranslations.mapValues { (_, m) -> m - key })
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
