package com.amantran.app.data

import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.Templates
import com.amantran.app.model.CardInfo
import com.amantran.app.model.EventFunction
import com.amantran.app.model.Group
import com.amantran.app.model.Guest
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.MessageSettings
import com.amantran.app.model.NameFlag
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus
import com.amantran.app.model.SlotTweak
import com.amantran.app.model.SlotKind
import com.amantran.app.model.Step
import com.amantran.app.model.TextAlign
import com.amantran.app.model.TextSlot
import org.json.JSONArray
import org.json.JSONObject

/** Saves the project as JSON on the phone. Unknown or missing fields fall back to defaults. */
object ProjectJson {
    private const val VERSION = 3

    private inline fun <reified E : Enum<E>> enumOf(value: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == value } ?: fallback

    private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key, "")
    private fun JSONObject.strOrNull(key: String): String? = if (!has(key) || isNull(key)) null else optString(key)
    private fun JSONObject.float(key: String, fallback: Float): Float =
        if (has(key) && !isNull(key)) optDouble(key, fallback.toDouble()).toFloat() else fallback

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray.strings(): List<String> = (0 until length()).map { optString(it) }

    fun toJson(p: Project): String = JSONObject().apply {
        put("version", VERSION)
        put("step", p.step.name)
        put("card", p.card?.let {
            JSONObject().put("width", it.width).put("height", it.height).put("fileName", it.fileName).put("revision", it.revision)
        } ?: JSONObject.NULL)
        put("namePlaced", p.namePlaced)
        put("slots", JSONArray().apply { p.slots.forEach { put(slotJson(it)) } })
        put("cardLanguage", p.cardLanguage.code)
        put("functions", JSONArray().apply { p.functions.forEach { put(functionJson(it)) } })
        put("groups", JSONArray().apply {
            p.groups.forEach { g -> put(JSONObject().put("id", g.id).put("name", g.name).put("persons", g.persons).put("functionIds", JSONArray(g.functionIds.toList()))) }
        })
        put("tagValues", JSONObject(p.tagValues as Map<*, *>))
        put("guests", JSONArray().apply { p.guests.forEach { put(guestJson(it)) } })
        put("message", JSONObject().put("language", p.message.language.code).put("body", p.message.body).put("edited", p.message.edited))
        put("whatsappPackage", p.whatsappPackage)
    }.toString()

    private fun slotJson(s: TextSlot) = JSONObject().apply {
        put("id", s.id)
        put("kind", s.kind.name)
        put("label", s.label)
        put("x", s.x.toDouble())
        put("y", s.y.toDouble())
        put("width", s.width.toDouble())
        put("size", s.size.toDouble())
        put("color", s.color)
        put("align", s.align.name)
        put("fonts", JSONObject().apply { s.fonts.forEach { (lang, key) -> put(lang.code, key) } })
        put("maxLines", s.maxLines)
        put("defaultValue", s.defaultValue)
    }

    private fun functionJson(f: EventFunction) = JSONObject().apply {
        put("id", f.id)
        put("name", f.name)
        put("date", f.date ?: JSONObject.NULL)
        put("dateText", f.dateText)
        put("time", f.time)
        put("venue", f.venue)
        put("address", f.address)
    }

    private fun guestJson(g: Guest) = JSONObject().apply {
        put("id", g.id)
        put("source", g.source.name)
        put("contactName", g.contactName)
        put("name", g.name)
        put("latinName", g.latinName ?: JSONObject.NULL)
        put("nativeNames", JSONObject().apply { g.nativeNames.forEach { (l, n) -> put(l.code, n) } })
        put("phone", g.phone)
        put("e164", g.e164 ?: JSONObject.NULL)
        put("numberStatus", g.numberStatus.name)
        put("onWhatsApp", g.onWhatsApp ?: JSONObject.NULL)
        put("flags", JSONArray(g.flags.map { it.name }))
        put("reviewed", g.reviewed)
        put("groupId", g.groupId ?: JSONObject.NULL)
        put("functionIds", g.functionIds?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
        put("persons", g.persons ?: JSONObject.NULL)
        put("cardOverrides", JSONObject(g.cardOverrides as Map<*, *>))
        put("extraSlots", JSONArray().apply { g.extraSlots.forEach { put(slotJson(it)) } })
        put("slotTweaks", JSONObject().apply {
            g.slotTweaks.forEach { (id, t) ->
                put(id, JSONObject().put("x", t.x.toDouble()).put("y", t.y.toDouble()).put("width", t.width.toDouble()).put("size", t.size.toDouble()))
            }
        })
        put("messageOverride", g.messageOverride ?: JSONObject.NULL)
        put("sendStatus", g.sendStatus.name)
        put("sentAt", g.sentAt ?: JSONObject.NULL)
    }

    fun fromJson(text: String): Project {
        val o = JSONObject(text)
        val defaults = ProjectLogic.newProject()
        val card = o.optJSONObject("card")?.let {
            CardInfo(it.optInt("width"), it.optInt("height"), it.str("fileName"), it.optLong("revision"))
        }?.takeIf { it.width > 0 && it.height > 0 }
        val message = o.optJSONObject("message")?.let {
            val lang = Lang.of(it.strOrNull("language"))
            MessageSettings(lang, it.strOrNull("body") ?: Templates.DEFAULTS.getValue(lang), it.optBoolean("edited"))
        } ?: defaults.message
        val version = o.optInt("version", 1)
        val slots = o.optJSONArray("slots")?.objects()?.map(::slotFrom) ?: emptyList()
        val functions = o.optJSONArray("functions")?.objects()?.map(::functionFrom) ?: emptyList()
        var guests = o.optJSONArray("guests")?.objects()?.map { guestFrom(it, slots) } ?: emptyList()
        val tagValues = o.optJSONObject("tagValues")?.let { t -> t.keys().asSequence().associateWith { t.optString(it) } }?.toMutableMap()
            ?: mutableMapOf()
        if (version < 3) {
            // Before 0.4 every guest listed all their functions; "all functions" now means "follow the group".
            val all = functions.map { it.id }.toSet()
            guests = guests.map { g -> if (g.functionIds == all) g.copy(functionIds = null) else g }
            // The couple and host typed on the old Card step become message tag values.
            val couple = if (message.language == Lang.EN) o.str("coupleNamesEnglish").ifBlank { o.str("coupleNames") }
            else o.str("coupleNames").ifBlank { o.str("coupleNamesEnglish") }
            if (couple.isNotBlank()) tagValues.putIfAbsent("couple", couple)
            if (o.str("hostLine").isNotBlank()) tagValues.putIfAbsent("host", o.str("hostLine"))
        }
        return Project(
            step = enumOf(o.strOrNull("step"), Step.CARD),
            card = card,
            namePlaced = o.optBoolean("namePlaced"),
            slots = slots,
            cardLanguage = Lang.of(o.strOrNull("cardLanguage")),
            functions = functions,
            groups = o.optJSONArray("groups")?.objects()?.map { g ->
                Group(
                    id = g.strOrNull("id") ?: com.amantran.app.model.newId(),
                    name = g.str("name"),
                    persons = g.str("persons"),
                    functionIds = g.optJSONArray("functionIds")?.strings()?.toSet() ?: emptySet(),
                )
            } ?: emptyList(),
            guests = guests,
            tagValues = tagValues,
            message = message,
            whatsappPackage = o.strOrNull("whatsappPackage") ?: Project.WHATSAPP,
        )
    }

    private fun slotFrom(o: JSONObject): TextSlot {
        val base = TextSlot.defaultName()
        val fonts = o.optJSONObject("fonts")?.let { f ->
            Lang.entries.associateWith { lang -> f.strOrNull(lang.code) ?: TextSlot.DEFAULT_FONTS.getValue(lang) }
        } ?: TextSlot.DEFAULT_FONTS
        return TextSlot(
            id = o.strOrNull("id") ?: "name",
            kind = enumOf(o.strOrNull("kind"), SlotKind.NAME),
            label = o.strOrNull("label") ?: base.label,
            x = o.float("x", base.x),
            y = o.float("y", base.y),
            width = o.float("width", base.width),
            size = o.float("size", base.size),
            color = if (o.has("color")) o.optInt("color", base.color) else base.color,
            align = enumOf(o.strOrNull("align"), TextAlign.CENTER),
            fonts = fonts,
            maxLines = o.optInt("maxLines", 2).coerceIn(1, 2),
            defaultValue = o.str("defaultValue"),
        )
    }

    private fun functionFrom(o: JSONObject) = EventFunction(
        id = o.strOrNull("id") ?: com.amantran.app.model.newId(),
        name = o.str("name"),
        date = o.strOrNull("date"),
        dateText = o.str("dateText"),
        time = o.str("time"),
        venue = o.str("venue"),
        address = o.str("address"),
    )

    private fun JSONObject.stringMap(key: String): Map<String, String> =
        optJSONObject(key)?.let { e -> e.keys().asSequence().associateWith { e.optString(it) } } ?: emptyMap()

    private fun guestFrom(o: JSONObject, slots: List<TextSlot>): Guest {
        // Before 0.4, values for extra boxes were kept for every guest; only real changes are edits.
        val oldExtras = o.stringMap("extras").filter { (id, v) -> slots.firstOrNull { it.id == id }?.defaultValue != v }
        return Guest(
            id = o.strOrNull("id") ?: com.amantran.app.model.newId(),
            source = enumOf(o.strOrNull("source"), GuestSource.MANUAL),
            contactName = o.str("contactName"),
            name = o.str("name"),
            latinName = o.strOrNull("latinName"),
            nativeNames = o.optJSONObject("nativeNames")?.let { n ->
                Lang.entries.filter { it != Lang.EN }.mapNotNull { l -> n.strOrNull(l.code)?.let { l to it } }.toMap()
            } ?: emptyMap(),
            phone = o.str("phone"),
            e164 = o.strOrNull("e164"),
            numberStatus = enumOf(o.strOrNull("numberStatus"), NumberStatus.INVALID),
            onWhatsApp = if (!o.has("onWhatsApp") || o.isNull("onWhatsApp")) null else o.optBoolean("onWhatsApp"),
            flags = o.optJSONArray("flags")?.strings()?.mapNotNull { n -> NameFlag.entries.firstOrNull { it.name == n } } ?: emptyList(),
            reviewed = o.optBoolean("reviewed"),
            groupId = o.strOrNull("groupId"),
            functionIds = if (!o.has("functionIds") || o.isNull("functionIds")) null else o.optJSONArray("functionIds")?.strings()?.toSet(),
            persons = o.strOrNull("persons"),
            cardOverrides = oldExtras + o.stringMap("cardOverrides"),
            extraSlots = o.optJSONArray("extraSlots")?.objects()?.map(::slotFrom) ?: emptyList(),
            slotTweaks = o.optJSONObject("slotTweaks")?.let { t ->
                t.keys().asSequence().mapNotNull { id ->
                    t.optJSONObject(id)?.let { v -> id to SlotTweak(v.float("x", 0.5f), v.float("y", 0.5f), v.float("width", 0.5f), v.float("size", 0.04f)) }
                }.toMap()
            } ?: emptyMap(),
            messageOverride = o.strOrNull("messageOverride"),
            sendStatus = enumOf(o.strOrNull("sendStatus"), SendStatus.PENDING),
            sentAt = if (!o.has("sentAt") || o.isNull("sentAt")) null else o.optLong("sentAt"),
        )
    }
}
