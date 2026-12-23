package com.singhsec.forgebill.wear

import android.content.Context

/** Cached phone state for Tile/complication/UI, updated via Data Layer. */
object WearState {
    private const val PREFS = "hammerbill_wear"

    data class Snapshot(
        val outstandingText: String = "$0",
        val clients: List<Pair<Long, String>> = emptyList(),
        val todayJobs: List<String> = emptyList(),
        val isPro: Boolean = false,
        val timerRunning: Boolean = false,
        val timerElapsedSec: Long = 0,
        val timerLabel: String = "",
        val timerUpdatedMs: Long = 0,
    )

    fun save(context: Context, s: Snapshot) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("outstanding", s.outstandingText)
            .putString("clients", s.clients.joinToString("\n") {
                "${it.first}|${it.second.replace(Regex("[\\r\\n]"), " ")}" })
            .putString("jobs", s.todayJobs.joinToString("\n") {
                it.replace(Regex("[\\r\\n]"), " ") })
            .putBoolean("isPro", s.isPro)
            .putBoolean("timerRunning", s.timerRunning)
            .putLong("timerElapsed", s.timerElapsedSec)
            .putString("timerLabel", s.timerLabel)
            .putLong("timerUpdated", s.timerUpdatedMs)
            .apply()
    }

    fun load(context: Context): Snapshot {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Snapshot(
            outstandingText = p.getString("outstanding", "$0") ?: "$0",
            clients = (p.getString("clients", "") ?: "").split("\n")
                .filter { it.contains("|") }
                .map { it.substringBefore("|").toLongOrNull()?.let { id ->
                    id to it.substringAfter("|") } }
                .filterNotNull(),
            todayJobs = (p.getString("jobs", "") ?: "").split("\n").filter { it.isNotBlank() },
            isPro = p.getBoolean("isPro", false),
            timerRunning = p.getBoolean("timerRunning", false),
            timerElapsedSec = p.getLong("timerElapsed", 0),
            timerLabel = p.getString("timerLabel", "") ?: "",
            timerUpdatedMs = p.getLong("timerUpdated", 0),
        )
    }

    /** Local optimistic timer so the watch works before the phone replies. */
    fun saveLocalTimer(context: Context, running: Boolean, elapsedSec: Long, label: String) {
        val s = load(context)
        save(context, s.copy(timerRunning = running, timerElapsedSec = elapsedSec,
            timerLabel = label, timerUpdatedMs = System.currentTimeMillis()))
    }
}
