package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.detection.check.*

/** Shared by the offline rehearsal and the private call. No call-control authority. */
internal object EndEvidence {
    private val highHarm = setOf(Kind.GIVE_CODE, Kind.GIVE_PIN, Kind.PIN_FOR_RECEIPT, Kind.SEND_MONEY, Kind.SHARE_SCREEN)
    private val corroboration = setOf(Kind.THREAT, Kind.SECRECY, Kind.CLAIMED_ROLE, Kind.BYPASS_WARNING)

    fun relevant(fact: Fact) = fact.kind in highHarm || fact.kind in corroboration

    fun qualifies(window: List<Evidence>): Boolean {
        val decision = Detector.evaluate(window)
        if (decision.level != Level.DANGER || decision.limitations.isNotEmpty()) return false
        val facts = window.flatMap { it.facts }
        return facts.any { demand ->
            demand.kind in highHarm && facts.any { cue ->
                cue.kind in corroboration && distinct(demand, cue)
            }
        }
    }

    private fun distinct(demand: Fact, cue: Fact): Boolean {
        val a = demand.range ?: return false
        val b = cue.range ?: return false
        return !a.isEmpty() && !b.isEmpty() && a.first >= 0 && b.first >= 0 &&
            (demand.itemId != cue.itemId || a.last < b.first || b.last < a.first)
    }
}
