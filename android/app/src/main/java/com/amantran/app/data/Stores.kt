package com.amantran.app.data

import android.content.Context
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Project
import java.io.File

/** Keeps the project and the card image in the app's private storage. */
class ProjectStore(context: Context) {
    private val dir = context.filesDir
    private val projectFile = File(dir, "project.json")
    val cardFile = File(dir, "card.jpg")

    fun load(): Project = try {
        if (projectFile.exists()) ProjectJson.fromJson(projectFile.readText()) else ProjectLogic.newProject()
    } catch (_: Exception) {
        // A damaged file shouldn't lock the host out; keep a copy and start fresh.
        projectFile.copyTo(File(dir, "project-damaged-${System.currentTimeMillis()}.json"), overwrite = true)
        ProjectLogic.newProject()
    }

    /** Writes to a temporary file first so a crash mid-write never leaves a half-saved project. */
    fun save(project: Project) {
        val tmp = File(dir, "project.json.tmp")
        tmp.writeText(ProjectJson.toJson(project))
        if (!tmp.renameTo(projectFile)) {
            projectFile.delete()
            tmp.renameTo(projectFile)
        }
    }

    fun clear() {
        projectFile.delete()
        cardFile.delete()
    }
}

/** The host's settings: the optional card-reading server and its pilot code. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString("serverUrl", "") ?: ""
        set(value) = prefs.edit().putString("serverUrl", value.trim().trimEnd('/')).apply()

    var pilotCode: String
        get() = prefs.getString("pilotCode", "") ?: ""
        set(value) = prefs.edit().putString("pilotCode", value.trim()).apply()

    /** The host's own number, for sending a test card. */
    var ownNumber: String
        get() = prefs.getString("ownNumber", "") ?: ""
        set(value) = prefs.edit().putString("ownNumber", value.trim()).apply()

    val serverConfigured: Boolean get() = serverUrl.isNotBlank()

    /** The language of the app's screens: "en", "hi" or "gu"; empty until the host picks one. */
    var appLanguage: String
        get() = prefs.getString("appLanguage", "") ?: ""
        set(value) = prefs.edit().putString("appLanguage", value).apply()

    /** True once the host has been through the welcome tour. */
    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(value) = prefs.edit().putBoolean("onboarded", value).apply()

    /** True once the host has seen the first-time tip for placing the name. */
    var namesSpelled: Boolean
        get() = prefs.getBoolean("namesSpelled", false)
        set(value) = prefs.edit().putBoolean("namesSpelled", value).apply()

    /** True once names spelled by the phone's translator (before IndicXlit) were dropped to be spelled again. */
    var namesByXlit: Boolean
        get() = prefs.getBoolean("namesByXlit", false)
        set(value) = prefs.edit().putBoolean("namesByXlit", value).apply()

    var seenPlacerTip: Boolean
        get() = prefs.getBoolean("seenPlacerTip", false)
        set(value) = prefs.edit().putBoolean("seenPlacerTip", value).apply()
}
