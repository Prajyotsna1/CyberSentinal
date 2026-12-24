package com.example.scamcallmonitor.phone

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Scripted provider. It has no handle to Telecom, contacts, audio or the dial pad draft. */
internal class PracticePhone(private val scope: CoroutineScope) : CallProvider<PracticePhone.Line> {
    class Line(var phase: Phase, val sim: Int) {
        var changed: (() -> Unit)? = null
        fun move(to: Phase) {
            phase = to
            changed?.invoke()
        }
    }

    val registry = PhoneCalls(this, scope)
    private val lines = mutableListOf<Line>()
    data class Audio(val muted: Boolean = false, val speaker: Boolean = false)
    val audio = MutableStateFlow(Audio())
    var withholdEnd = false

    fun incoming() {
        if (lines.size < 2 && lines.none { it.phase == Phase.RINGING }) add(Phase.RINGING, if (lines.firstOrNull()?.sim == 1) 2 else 1)
    }

    fun outgoing(sim: Int) {
        if (lines.isNotEmpty() || sim !in 1..2) return
        val line = add(Phase.DIALING, sim)
        scope.launch {
            delay(1_000)
            if (line in lines && line.phase == Phase.DIALING) line.move(Phase.ACTIVE)
        }
    }

    private fun add(phase: Phase, sim: Int) = Line(phase, sim).also {
        lines.add(it)
        registry.add(it)
    }

    override fun watch(call: Line, changed: () -> Unit): () -> Unit {
        call.changed = changed
        return {
            call.changed = null
            lines.remove(call)
            if (lines.isEmpty()) {
                audio.value = Audio()
                withholdEnd = false
            }
        }
    }

    override fun read(call: Line) = if (call in lines) CallState(call.phase, canHold = true, simSlot = call.sim) else null

    override fun send(call: Line, control: Control, digit: Char?) {
        when (control) {
            Control.ANSWER, Control.RESUME -> {
                lines.filter { it !== call && it.phase == Phase.ACTIVE }.forEach { it.move(Phase.HELD) }
                call.move(Phase.ACTIVE)
            }
            Control.HOLD -> call.move(Phase.HELD)
            Control.TONE -> Unit
            Control.DECLINE, Control.END -> if (!withholdEnd) {
                call.move(Phase.DISCONNECTING)
                scope.launch { delay(500); call.move(Phase.ENDED) }
            }
        }
    }
}
