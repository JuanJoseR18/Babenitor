package com.uvitos.babenitor.alerts

/** An alert to publish now, stamped with the time its event started. */
data class FiredAlert(val condition: AlertCondition, val occurredAtMillis: Long)

/**
 * Remembers which events are active and decides when each one is notified:
 * once when it starts, never again while it lasts.
 *
 * During a pause, events whose condition has [AlertCondition.bypassPause]
 * (safety and disconnection) are still notified at once. The rest wait: if they
 * end during the pause they are dropped, and if they are still active when the
 * pause ends they are notified then, with the time they started.
 *
 * Pure Kotlin, no Android, so it can be unit tested.
 */
class AlertTracker {
    private class Event(val condition: AlertCondition, val startedAtMillis: Long, var notified: Boolean)

    private val events = linkedMapOf<String, Event>()

    var pausedUntilMillis: Long? = null
        private set

    val activeKeys: Set<String> get() = events.keys.toSet()

    fun isActive(key: String): Boolean = key in events

    fun isPaused(nowMillis: Long): Boolean = pausedUntilMillis?.let { it > nowMillis } == true

    /** Marks [key] active. Returns the alert to notify now, or null if it is already active or held by the pause. */
    fun raise(key: String, condition: AlertCondition, nowMillis: Long): FiredAlert? {
        if (key in events) return null
        val notifyNow = condition.bypassPause || !isPaused(nowMillis)
        events[key] = Event(condition, nowMillis, notified = notifyNow)
        return if (notifyNow) FiredAlert(condition, nowMillis) else null
    }

    /** The event ended. Returns true if it was active. */
    fun clear(key: String): Boolean = events.remove(key) != null

    fun pause(untilMillis: Long) {
        pausedUntilMillis = untilMillis
    }

    /** Ends the pause. Returns the held events that are still active, oldest first. */
    fun resume(): List<FiredAlert> {
        pausedUntilMillis = null
        return events.values
            .filter { !it.notified }
            .onEach { it.notified = true }
            .map { FiredAlert(it.condition, it.startedAtMillis) }
            .sortedBy { it.occurredAtMillis }
    }
}
