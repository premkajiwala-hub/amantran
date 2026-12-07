package com.amantran.app.logic

import com.amantran.app.model.Guest
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus

/** Who is sent to next, and who the floating panel's Previous and Next move between. */
object SendQueue {
    /** True when nothing stops this guest's card from being sent (a name and a usable number). */
    fun sendable(p: Project, g: Guest): Boolean = ProjectLogic.guestIssues(g, p.guests).none { it in ProjectLogic.BLOCKING }

    /** Every guest who can be sent to, in list order. */
    fun route(p: Project): List<Guest> = p.guests.filter { sendable(p, it) }

    /**
     * The guests Previous and Next move between: everyone not sent yet (skipped and failed ones
     * stay), plus [current] itself so the panel knows where it is.
     */
    fun open(p: Project, current: String?): List<Guest> =
        route(p).filter { it.sendStatus != SendStatus.SENT || it.id == current }

    /** The guest [step] places before (-1) or after (+1) [id] among those not sent yet. */
    fun neighbour(p: Project, id: String?, step: Int): Guest? {
        val list = open(p, id)
        val i = list.indexOfFirst { it.id == id }
        return if (i < 0) null else list.getOrNull(i + step)
    }

    /** The first guest still waiting, in list order. */
    fun nextToSend(p: Project, skip: String? = null): Guest? =
        p.guests.firstOrNull { it.id != skip && it.sendStatus == SendStatus.PENDING && sendable(p, it) }

    /** The first guest still waiting after [after] in list order, else the first one waiting. */
    fun nextWaiting(p: Project, after: String?): Guest? {
        val list = route(p).filter { it.sendStatus == SendStatus.PENDING || it.id == after }
        val i = list.indexOfFirst { it.id == after }
        return list.drop(i + 1).firstOrNull { it.id != after } ?: list.firstOrNull { it.id != after }
    }

    /** Guests who can be sent to and haven't been yet. */
    fun remaining(p: Project): Int = route(p).count { it.sendStatus != SendStatus.SENT }

    fun total(p: Project): Int = route(p).size

    /** Every guest who can be sent to has their card. */
    fun allSent(p: Project): Boolean = route(p).let { r -> r.isNotEmpty() && r.all { it.sendStatus == SendStatus.SENT } }
}
