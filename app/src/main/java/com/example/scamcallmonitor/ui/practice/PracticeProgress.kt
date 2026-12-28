package com.example.scamcallmonitor.ui.practice

/** Session only. Taking extra care with an ordinary message never counts as a mistake. */
internal data class PracticeProgress(
    val completed: Set<Topic> = emptySet(),
    private val missed: Map<Topic, Int> = emptyMap()
) {
    val suggested get() = missed.maxByOrNull { it.value }?.key

    fun finish(topic: Topic, missedDemand: Boolean) = PracticeProgress(
        completed + topic,
        if (missedDemand) missed + (topic to (missed[topic] ?: 0) + 1) else missed - topic
    )
}
