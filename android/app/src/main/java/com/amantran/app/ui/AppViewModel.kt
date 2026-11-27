package com.amantran.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amantran.app.data.ApiException
import com.amantran.app.data.ProjectStore
import com.amantran.app.data.ServerApi
import com.amantran.app.data.SettingsStore
import com.amantran.app.logic.Import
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
import com.amantran.app.platform.WhatsApp
import kotlinx.coroutines.Dispatchers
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
enum class Overlay { SETTINGS, PLACE_NAME, CONTACTS }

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

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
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

    fun addExtraSlot(label: String, defaultValue: String): String {
        val id = "extra-" + System.currentTimeMillis()
        update { p ->
            val name = p.nameSlot ?: TextSlot.defaultName()
            val slot = name.copy(
                id = id,
                kind = SlotKind.EXTRA,
                label = label.ifBlank { "Text" },
                y = (name.y + 0.06f).coerceAtMost(0.95f),
                width = name.width * 0.6f,
                size = name.size * 0.8f,
                maxLines = 1,
                defaultValue = defaultValue,
            )
            p.copy(slots = p.slots + slot, guests = p.guests.map { it.copy(extras = it.extras + (id to defaultValue)) })
        }
        return id
    }

    fun removeSlot(id: String) = update { p ->
        p.copy(slots = p.slots.filter { it.id != id || it.kind == SlotKind.NAME }, guests = p.guests.map { it.copy(extras = it.extras - id) })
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

    fun convertNames(target: Lang) {
        val guests = _project.value.guests
        if (guests.isEmpty()) return
        viewModelScope.launch {
            _busy.value = "Writing names in ${target.english}…"
            try {
                val sources = guests.map { it.latinName ?: it.name }
                val out = withContext(Dispatchers.IO) { sources.chunked(300).flatMap { api.transliterate(target, it) } }
                val byId = guests.indices.associate { guests[it].id to out[it] }
                update { p ->
                    p.copy(guests = p.guests.map { g -> byId[g.id]?.let { g.copy(latinName = g.latinName ?: g.name, name = it) } ?: g })
                }
                bumpEdits()
                message("Names written in ${target.english}. You can still edit each one.", "Undo") { restoreLatinNames() }
            } catch (e: ApiException) {
                message(e.message ?: "Couldn't convert the names.")
            } finally {
                _busy.value = null
            }
        }
    }

    fun restoreLatinNames() {
        update { p -> p.copy(guests = p.guests.map { g -> g.latinName?.let { g.copy(name = it, latinName = null) } ?: g }) }
        bumpEdits()
    }

    // ---------- Sending ----------

    private suspend fun fullCardBitmap(): Bitmap? = cardLock.withLock {
        val revision = _project.value.card?.revision ?: return null
        fullCard?.takeIf { it.first == revision }?.second?.let { return it }
        val bitmap = withContext(Dispatchers.IO) { CardLoader.loadFull(store.cardFile) } ?: return null
        fullCard = revision to bitmap
        bitmap
    }

    fun texts(project: Project, guest: Guest?, sampleName: String = "Shri Rameshbhai Patel"): Map<String, String> =
        project.slots.associate { it.id to ProjectLogic.slotText(it, guest, sampleName) }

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
                val drawn = CardPainter.render(context, card, p.slots, texts(p, guest))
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
                CardPainter.render(context, base, p.slots, texts(p, guest))
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun awaitReturn(guestId: String) {
        awaitingReturn = guestId
    }

    /** Called when Amantran comes back to the front, e.g. after the host sends in WhatsApp. */
    fun onResumed() {
        val id = awaitingReturn ?: return
        awaitingReturn = null
        val guest = _project.value.guests.firstOrNull { it.id == id } ?: return
        if (guest.sendStatus == SendStatus.SENT) return
        val before = guest.sendStatus
        setSendStatus(id, SendStatus.SENT)
        message("Marked ${guest.name} as sent", "Undo") { setSendStatus(id, before) }
    }

    fun setSendStatus(id: String, status: SendStatus) = updateGuest(id) {
        it.copy(sendStatus = status, sentAt = if (status == SendStatus.SENT) System.currentTimeMillis() else null)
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
