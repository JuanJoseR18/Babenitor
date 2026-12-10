package com.uvitos.babenitor.alerts

/**
 * The same event is not notified again until this long after its last notification,
 * even if it ended and started again in between (HU-11). Provisional value (P8).
 */
const val REALERT_AFTER_MS = 60_000L

/** An alert to publish now, stamped with the time its event started. */
data class FiredAlert(val condition: AlertCondition, val occurredAtMillis: Long)

/**
 * Remembers which events are active and decides when each one is notified:
 * once when it starts, never again while it lasts. If the same event ends and
 * starts again within [REALERT_AFTER_MS] of its last notification, the new one is
 * grouped with it and not notified. Only notifications that were delivered count,
 * so grouping never hides an alert the caregiver did not get. Alerts with
 * [AlertCondition.bypassPause] are never grouped either: a repeated fall must
 * ring again, and a board that drops again right after "conectado de nuevo" must
 * not look connected.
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

    /** When each event key was last notified. */
    private val lastNotifiedAt = mutableMapOf<String, Long>()

    var pausedUntilMillis: Long? = null
        private set

    val activeKeys: Set<String> get() = events.keys.toSet()

    fun isActive(key: String): Boolean = key in events

    fun isPaused(nowMillis: Long): Boolean = pausedUntilMillis?.let { it > nowMillis } == true

    /** Marks [key] active. Returns the alert to notify now, or null if it is already active or held by the pause. */
    fun raise(key: String, condition: AlertCondition, nowMillis: Long): FiredAlert? {
        if (key in events) return null
        lastNotifiedAt.values.removeAll { nowMillis - it >= REALERT_AFTER_MS }
        if (!condition.bypassPause && key in lastNotifiedAt) {
            // Grouped with the notification the caregiver got a moment ago.
            events[key] = Event(condition, nowMillis, notified = true)
            return null
        }
        val notifyNow = condition.bypassPause || !isPaused(nowMillis)
        events[key] = Event(condition, nowMillis, notified = notifyNow)
        if (!notifyNow) return null
        lastNotifiedAt[key] = nowMillis
        return FiredAlert(condition, nowMillis)
    }

    /** The event ended. Returns true if it was active. */
    fun clear(key: String): Boolean = events.remove(key) != null

    fun pause(untilMillis: Long) {
        pausedUntilMillis = untilMillis
    }

    /** Ends the pause at [nowMillis]. Returns the held events that are still active, oldest first. */
    fun resume(nowMillis: Long): List<FiredAlert> {
        pausedUntilMillis = null
        return events.entries
            .filter { !it.value.notified }
            .onEach { (key, event) ->
                event.notified = true
                lastNotifiedAt[key] = nowMillis
            }
            .map { FiredAlert(it.value.condition, it.value.startedAtMillis) }
            .sortedBy { it.occurredAtMillis }
    }
}
