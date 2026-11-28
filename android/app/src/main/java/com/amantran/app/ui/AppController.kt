package com.amantran.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import com.amantran.app.data.ApiException
import com.amantran.app.data.ProjectStore
import com.amantran.app.data.ServerApi
import com.amantran.app.data.SettingsStore
import com.amantran.app.logic.Import
import com.amantran.app.logic.MessageTranslate
import com.amantran.app.logic.Templates
import com.amantran.app.logic.ImportRow
import com.amantran.app.logic.Phone
import com.amantran.app.logic.ProjectLogic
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
    private val api = ServerApi(settings)

    private val _project = MutableStateFlow(ProjectLogic.newProject())
    val project: StateFlow<Project> = _project.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Text for the "please wait" dialog; null when nothing is running. */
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
            _project.value = if (p.card != null && preview == null) p.copy(card = null, step = Step.CARD) else p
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
            message("Started a new invitation list.")
        }
    }

    // ---------- Card ----------

    fun pickCard(uri: Uri) {
        viewModelScope.launch {
            _busy.value = "Opening your card…"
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
                message(e.message ?: "Couldn't open this file.")
            } catch (e: OutOfMemoryError) {
                message("This file is too big to open. Try a smaller photo or PDF.")
            } catch (e: Exception) {
                message("Couldn't open this file. Try a JPG, PNG or PDF.")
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
            _busy.value = "Opening page ${index + 1}…"
            try {
                saveCard(withContext(Dispatchers.IO) { CardLoader.renderPdfPage(context, choice.uri, index) }, "${choice.fileName} · page ${index + 1}")
            } catch (e: CardLoadException) {
                message(e.message ?: "Couldn't open this page.")
            } catch (e: Exception) {
                message("Couldn't open this page.")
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
            message("Drag the name to where it goes on your card.")
        } else {
            message("Card changed. The name kept its place; check it with Place name.")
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
                label = label.ifBlank { if (kind == SlotKind.PERSONS) "Persons invited" else "Text" },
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

    fun readCardWithAi() {
        val card = _project.value.card ?: return
        viewModelScope.launch {
            _busy.value = "Reading your card… this can take up to a minute."
            try {
                val reading = withContext(Dispatchers.IO) {
                    val bytes = store.cardFile.readBytes()
                    api.readCard(Base64.encodeToString(bytes, Base64.NO_WRAP), card.width, card.height)
                }
                if (!reading.isInvitation) {
                    message("This doesn't look like an invitation card. You can still fill in the details by hand.")
                    return@launch
                }
                update { ServerApi.applyReading(it, reading) }
                bumpEdits()
                _overlay.value = Overlay.PLACE_NAME
                message(
                    if (reading.nameBlankFound) "Found where the name goes. Check it and tap Done."
                    else "Couldn't find a clear blank for the name, so it's a guess. Drag it into place.",
                )
            } catch (e: ApiException) {
                message(e.message ?: "Card reading failed.")
            } catch (e: Exception) {
                message("Card reading failed. You can fill in the details by hand.")
            } finally {
                _busy.value = null
            }
        }
    }

    fun testServer(url: String, code: String) {
        settings.serverUrl = url
        settings.pilotCode = code
        viewModelScope.launch {
            _busy.value = "Checking the server…"
            try {
                withContext(Dispatchers.IO) { api.ping() }
                message("Connected. Card reading is ready.")
            } catch (e: ApiException) {
                message(e.message ?: "Couldn't connect.")
            } finally {
                _busy.value = null
            }
        }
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
                ContactsState.Failed("Amantran needs permission to read your contacts.")
            } catch (e: Exception) {
                ContactsState.Failed("Couldn't read your contacts.")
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
            _busy.value = "Reading the file…"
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
                    message("No guests found in this file.")
                } else {
                    reportAdded(addImportRows(rows))
                }
            } catch (e: Exception) {
                message("Couldn't read this file. Use a .vcf (contacts) or .csv file.")
            } finally {
                _busy.value = null
            }
        }
    }

    fun reportAdded(r: AddResult) {
        val parts = mutableListOf("Added ${r.added} guest${if (r.added == 1) "" else "s"}")
        if (r.alreadyThere > 0) parts += "${r.alreadyThere} already in the list"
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
        message("Removed ${guest.name.ifBlank { guest.phone }}", "Undo") {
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
    fun convertNames(target: Lang, onlyMissing: Boolean = false) {
        if (target == Lang.EN) return
        val todo = _project.value.guests.filter { g ->
            val current = g.nativeNames[target]
            !(onlyMissing && current != null) && MessageTranslate.needsScript(g.name, target)
        }
        if (todo.isEmpty()) {
            message("All names are already in ${target.native}.")
            return
        }
        viewModelScope.launch {
            _busy.value = "Writing ${todo.size} names in ${target.native}… The first time, this downloads the language (about 30 MB)."
            try {
                val out = OnDeviceTranslator.translate(todo.map { it.name }, Lang.EN, target)
                val byId = todo.indices.associate { todo[it].id to out[it].trim() }
                update { p -> p.copy(guests = p.guests.map { g -> byId[g.id]?.let { g.copy(nativeNames = g.nativeNames + (target to it)) } ?: g }) }
                bumpEdits()
                message("${todo.size} names written in ${target.native}. Check them on the Names step.", "Undo") { clearNativeNames(target, todo.map { it.id }.toSet()) }
            } catch (e: Exception) {
                message("Couldn't write the names in ${target.english}. Check the internet for the first download and try again.")
            } finally {
                _busy.value = null
            }
        }
    }

    fun clearNativeNames(target: Lang, ids: Set<String>? = null) {
        update { p -> p.copy(guests = p.guests.map { g -> if (ids == null || g.id in ids) g.copy(nativeNames = g.nativeNames - target) else g }) }
        bumpEdits()
    }

    /** Old builds wrote converted names over the English ones; this puts the English back. */
    fun restoreLatinNames() {
        update { p -> p.copy(guests = p.guests.map { g -> g.latinName?.let { g.copy(name = it, latinName = null) } ?: g }) }
        bumpEdits()
    }

    /**
     * Translates the host's own message (and the values of its tags) into [target], keeping {tags},
     * line breaks and emoji as they are.
     */
    fun translateMessage(target: Lang) {
        val p0 = _project.value
        val body = p0.message.body
        val from = MessageTranslate.scriptOf(body.replace(Templates.TOKEN, ""))
        if (from == target) {
            update { it.copy(message = it.message.copy(language = target)) }
            bumpEdits()
            return
        }
        viewModelScope.launch {
            _busy.value = "Translating your message to ${target.native}… The first time, this downloads the language (about 30 MB)."
            try {
                val pieces = MessageTranslate.pieces(body)
                val words = pieces.filter { it.translate }.map { it.text }
                val values = p0.tagValues.filterValues { it.isNotBlank() && MessageTranslate.scriptOf(it) == from }
                val out = OnDeviceTranslator.translate(words + values.values.toList(), from, target)
                val newBody = MessageTranslate.join(pieces, out.take(words.size))
                val newValues = values.keys.zip(out.drop(words.size)).toMap()
                update { p -> p.copy(message = p.message.copy(language = target, body = newBody, edited = true), tagValues = p.tagValues + newValues) }
                bumpEdits()
                message("Message translated to ${target.native}. Please read it once and fix any words.", "Undo") {
                    update { p -> p.copy(message = p0.message, tagValues = p0.tagValues) }
                    bumpEdits()
                }
                if (ProjectLogic.namesMissingScript(_project.value, target).isNotEmpty()) convertNames(target, onlyMissing = true)
            } catch (e: Exception) {
                message("Couldn't translate. Check the internet for the first download and try again.")
            } finally {
                _busy.value = null
            }
        }
    }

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
        _busy.value = "Preparing ${guest.name.ifBlank { "the" }}'s card…"
        return try {
            val card = fullCardBitmap() ?: run {
                message("The card picture is missing. Choose your card again on the Card step.")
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
            message("Not enough memory to draw the card. Close other apps and try again.")
            null
        } catch (e: Exception) {
            message("Couldn't prepare the card.")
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

    private fun progress(): Pair<Int, Int> {
        val p = _project.value
        return p.guests.count { it.sendStatus == SendStatus.SENT } to p.guests.size
    }

    /**
     * Draws the guest's card and opens their WhatsApp chat with it. [launcher] is the screen when
     * sending from Amantran, or the app itself when the bubble sends from inside WhatsApp.
     */
    suspend fun openWhatsApp(launcher: android.content.Context, guest: Guest, direct: Boolean = true): Boolean {
        val file = prepareCard(guest) ?: return false
        val p = _project.value
        val result = WhatsApp.share(launcher, file, ProjectLogic.messageFor(p, guest), if (direct) guest.e164 else null, p.whatsappPackage)
        if (result is WhatsApp.Result.Failed) {
            message(result.message)
            if (NextGuestBubble.isShowing) NextGuestBubble.show(app, NextGuestBubble.State.Error(result.message), bubbleActions)
            return false
        }
        awaiting = guest.id
        if (NextGuestBubble.canShow(app)) {
            val (sent, total) = progress()
            NextGuestBubble.show(app, NextGuestBubble.State.Waiting(guest.name, sent, total), bubbleActions)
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
        val next = nextToSend(skip = after)
        if (next == null) {
            val (sent, total) = progress()
            NextGuestBubble.show(app, NextGuestBubble.State.Done(sent, total), bubbleActions)
            return
        }
        NextGuestBubble.show(app, NextGuestBubble.State.Preparing(next.name), bubbleActions)
        viewModelScope.launch { openWhatsApp(app, next) }
    }

    private val bubbleActions: NextGuestBubble.Actions = object : NextGuestBubble.Actions {
        override fun sent() {
            val id = awaiting
            if (id != null) confirmSent(id, sent = true)
            sendNextFromBubble(id)
        }

        override fun skip() {
            val id = awaiting
            if (id != null) {
                setSendStatus(id, SendStatus.SKIPPED)
                awaiting = null
            }
            sendNextFromBubble(id)
        }

        override fun retry() {
            val guest = _project.value.guests.firstOrNull { it.id == awaiting } ?: return
            NextGuestBubble.show(app, NextGuestBubble.State.Preparing(guest.name), bubbleActions)
            viewModelScope.launch { openWhatsApp(app, guest) }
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

    // ---------- Functions and groups ----------

    fun saveFunction(f: com.amantran.app.model.EventFunction) = update { p ->
        if (p.functions.any { it.id == f.id }) {
            p.copy(functions = p.functions.map { if (it.id == f.id) f else it })
        } else {
            // A new function: every group is invited unless the host changes it.
            p.copy(functions = p.functions + f, groups = p.groups.map { it.copy(functionIds = it.functionIds + f.id) })
        }
    }

    fun removeFunction(id: String) = update { p ->
        p.copy(
            functions = p.functions.filter { it.id != id },
            groups = p.groups.map { it.copy(functionIds = it.functionIds - id) },
            guests = p.guests.map { g -> g.functionIds?.let { g.copy(functionIds = it - id) } ?: g },
        )
    }

    fun saveGroup(g: com.amantran.app.model.Group) = update { p ->
        if (p.groups.any { it.id == g.id }) p.copy(groups = p.groups.map { if (it.id == g.id) g else it })
        else p.copy(groups = p.groups + g)
    }

    fun removeGroup(id: String) = update { p ->
        p.copy(groups = p.groups.filter { it.id != id }, guests = p.guests.map { if (it.groupId == id) it.copy(groupId = null) else it })
    }

    /** Puts guests in a group (or no group). They follow the group's functions and persons again. */
    fun assignGroup(guestIds: Set<String>, groupId: String?) = update { p ->
        p.copy(guests = p.guests.map { if (it.id in guestIds) it.copy(groupId = groupId, functionIds = null, persons = null) else it })
    }

    fun setTagValue(key: String, value: String) = update { p -> p.copy(tagValues = p.tagValues + (key to value)) }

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
