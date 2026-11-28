package com.amantran.app.data

import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.Templates
import com.amantran.app.model.EventFunction
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import com.amantran.app.model.SlotKind
import com.amantran.app.model.TextSlot
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val code: String, message: String) : Exception(message)

/** A blank on the card found by the AI, in the pixels of the image that was sent. */
data class Blank(val kind: String, val label: String, val x: Float, val y: Float, val width: Float, val height: Float, val color: Int?)

data class CardReading(
    val isInvitation: Boolean,
    val language: Lang,
    val coupleNames: String,
    val coupleNamesEnglish: String,
    val hostLine: String,
    val functions: List<EventFunction>,
    val blanks: List<Blank>,
    val nameBlankFound: Boolean,
    val sentWidth: Int,
    val sentHeight: Int,
)

/**
 * Talks to the optional card-reading server (the api/ folder of this repository, deployed on
 * Vercel). The app works without it: the host places the name and types the details by hand.
 */
class ServerApi(private val settings: SettingsStore) {

    private fun post(path: String, body: JSONObject, timeoutMs: Int = 90_000): JSONObject {
        val base = settings.serverUrl
        if (base.isBlank()) throw ApiException("no_server", "Card reading isn't set up. Add the server address in Settings.")
        val url = try {
            URL("$base/api/$path")
        } catch (_: Exception) {
            throw ApiException("bad_url", "The server address in Settings doesn't look right.")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-amantran-code", settings.pilotCode)
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val status = conn.responseCode
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            val json = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
            if (status !in 200..299) {
                val code = json.optString("error", "server")
                val message = json.optString("message", "").ifBlank {
                    when (status) {
                        401 -> "The pilot code in Settings is wrong."
                        404 -> "No card-reading server at that address."
                        else -> "Something went wrong ($status)."
                    }
                }
                throw ApiException(code, message)
            }
            return json
        } catch (e: ApiException) {
            throw e
        } catch (_: IOException) {
            throw ApiException("offline", "Couldn't reach the card-reading server. Check the internet and the address in Settings.")
        } finally {
            conn.disconnect()
        }
    }

    /** Checks the address and pilot code without using any AI credit. */
    fun ping() {
        post("ping", JSONObject(), timeoutMs = 20_000)
    }

    fun readCard(jpegBase64: String, width: Int, height: Int): CardReading {
        val body = JSONObject().put("image", jpegBase64).put("mediaType", "image/jpeg").put("width", width).put("height", height)
        val json = post("read-card", body)
        val r = json.getJSONObject("reading")
        val sent = json.optJSONObject("sentSize")
        fun arr(key: String): List<JSONObject> = r.optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } } ?: emptyList()
        return CardReading(
            isInvitation = r.optBoolean("is_invitation", true),
            language = Lang.of(r.optString("language")),
            coupleNames = r.optString("couple_names").trim(),
            coupleNamesEnglish = r.optString("couple_names_english").trim(),
            hostLine = r.optString("host_line").trim(),
            functions = arr("functions").map {
                EventFunction(
                    name = it.optString("name").trim(),
                    date = ProjectLogic.cleanDate(it.optString("date")),
                    dateText = it.optString("date_text").trim(),
                    time = ProjectLogic.cleanTime(it.optString("time")),
                    venue = it.optString("venue").trim(),
                    address = it.optString("address").trim(),
                )
            },
            blanks = arr("guest_blanks").map {
                Blank(
                    kind = it.optString("kind"),
                    label = it.optString("label").trim(),
                    x = it.optDouble("x", 0.0).toFloat(),
                    y = it.optDouble("y", 0.0).toFloat(),
                    width = it.optDouble("width", 0.0).toFloat(),
                    height = it.optDouble("height", 0.0).toFloat(),
                    color = parseColor(it.optString("text_color")),
                )
            },
            nameBlankFound = r.optBoolean("name_blank_found"),
            sentWidth = sent?.optInt("width", width) ?: width,
            sentHeight = sent?.optInt("height", height) ?: height,
        )
    }

    /** Writes names in Gujarati or Hindi letters, the way families write them on cards. */
    fun transliterate(target: Lang, names: List<String>): List<String> {
        val body = JSONObject().put("target", target.code).put("names", JSONArray(names))
        val out = post("transliterate", body).optJSONArray("names") ?: throw ApiException("unreadable", "Couldn't convert the names.")
        if (out.length() != names.size) throw ApiException("unreadable", "Couldn't convert the names. Try again.")
        return (0 until out.length()).map { out.optString(it) }
    }

    companion object {
        fun parseColor(hex: String?): Int? {
            val h = hex?.trim()?.removePrefix("#") ?: return null
            if (!Regex("^[0-9a-fA-F]{6}$").matches(h)) return null
            return (0xFF000000 or h.toLong(16)).toInt()
        }

        /** Turns the AI's reading into the project's details and text boxes. */
        fun applyReading(project: Project, reading: CardReading): Project {
            val card = project.card ?: return project
            val lang = if (reading.language == Lang.HI || reading.language == Lang.GU) reading.language else Lang.EN
            val kx = 1f / reading.sentWidth.coerceAtLeast(1)
            val ky = 1f / reading.sentHeight.coerceAtLeast(1)
            val aspect = card.height.toFloat() / card.width
            val slots = mutableListOf<TextSlot>()
            var extraIndex = 0
            for (b in reading.blanks) {
                if (b.width <= 0f || b.height <= 0f) continue
                val w = (b.width * kx).coerceIn(0.05f, 1f)
                val hFrac = (b.height * ky).coerceIn(0.01f, 0.5f)
                // Text size as a share of the card's width: about 80% of the blank's height.
                val size = (hFrac * aspect * 0.8f).coerceIn(0.015f, 0.12f)
                val cx = ((b.x + b.width / 2) * kx).coerceIn(0f, 1f)
                val cy = ((b.y + b.height / 2) * ky).coerceIn(0f, 1f)
                val color = b.color ?: TextSlot.DEFAULT_COLOR
                if (b.kind == "name") {
                    if (slots.any { it.kind == SlotKind.NAME }) continue
                    slots += TextSlot.defaultName(color).copy(x = cx, y = cy, width = w, size = size)
                } else {
                    extraIndex++
                    slots += TextSlot(
                        id = "extra-$extraIndex",
                        // A "number of persons" blank follows each guest's group.
                        kind = if (b.kind == "guest_count") SlotKind.PERSONS else SlotKind.EXTRA,
                        label = if (b.kind == "guest_count") "Persons invited" else b.label.ifBlank { "Guest detail" },
                        x = cx, y = cy, width = w, size = size, color = color,
                        maxLines = 1,
                        defaultValue = if (b.kind == "guest_count") ProjectLogic.COUNT_DEFAULTS.getValue(lang) else "",
                    )
                }
            }
            if (slots.none { it.kind == SlotKind.NAME }) slots.add(0, project.nameSlot ?: TextSlot.defaultName())
            val msgLang = if (project.message.edited) project.message.language else lang
            val couple = if (msgLang == Lang.EN) reading.coupleNamesEnglish.ifBlank { reading.coupleNames }
            else reading.coupleNames.ifBlank { reading.coupleNamesEnglish }
            val values = project.tagValues.toMutableMap()
            if (couple.isNotBlank()) values["couple"] = couple
            if (reading.hostLine.isNotBlank()) values["host"] = reading.hostLine
            return project.copy(
                slots = slots,
                namePlaced = false,
                cardLanguage = lang,
                tagValues = values,
                functions = reading.functions,
                // New functions: everyone follows their group again; old per-guest choices no longer apply.
                guests = project.guests.map { it.copy(functionIds = null) },
                groups = project.groups.map { it.copy(functionIds = reading.functions.map { f -> f.id }.toSet()) },
                message = if (project.message.edited) project.message else project.message.copy(language = lang, body = Templates.DEFAULTS.getValue(lang)),
            )
        }
    }
}
