package com.overdrive.app.location

internal data class TrackedRoad(val name: String, val expiresAtMillis: Long)

/**
 * Keep a confirmed road through brief uncertainty. A different road needs repeated
 * matches and movement, so a fix at a junction or drift at a traffic light cannot switch it.
 */
internal class CurrentRoadTracker {
    private data class Candidate(val name: String, val firstFix: RoadFix, val count: Int)

    private var tracked: TrackedRoad? = null
    private var candidate: Candidate? = null
    private var previousFixAt: Long? = null

    fun current(nowMillis: Long): TrackedRoad? = tracked?.takeIf { nowMillis < it.expiresAtMillis }

    fun addFix(fix: RoadFix, roadName: String?, previousRoadPlausible: Boolean = false) {
        val now = fix.elapsedMillis
        previousFixAt?.let { last ->
            if (now <= last) return
            if (now - last >= SPEED_FRESHNESS_MILLIS) candidate = null
        }
        previousFixAt = now

        val current = current(now)
        // Fresh, ambiguous fixes at a red light can still support the approach road.
        if (current != null && (current.name == roadName || (roadName == null && previousRoadPlausible))) {
            confirm(current.name, now)
            return
        }
        if (roadName == null) {
            forgetCandidate()
            return
        }

        val pending = candidate?.takeIf { it.name == roadName }?.let { it.copy(count = it.count + 1) }
            ?: Candidate(roadName, fix, 1)
        candidate = pending
        val elapsed = now - pending.firstFix.elapsedMillis
        if (current == null) {
            if (pending.count >= 2 && elapsed >= 1_000) confirm(roadName, now)
            return
        }

        val movement = offsetMeters(pending.firstFix.point, fix.point).distanceMeters
        val minimumMotion = maxOf(12.0, pending.firstFix.accuracyMeters + fix.accuracyMeters)
        if (pending.count >= 3 && elapsed >= 2_000 && movement >= minimumMotion) confirm(roadName, now)
    }

    fun forgetCandidate() {
        candidate = null
    }

    fun reset() {
        tracked = null
        candidate = null
        previousFixAt = null
    }

    private fun confirm(name: String, now: Long) {
        tracked = TrackedRoad(name, now + HOLD_MILLIS)
        candidate = null
    }

    private companion object {
        const val HOLD_MILLIS = 12_000L
    }
}
