package com.maknoon.mizan.core.domain.saver

/** Accumulated packets and bytes for one attribution bucket. */
data class TrafficCount(val packets: Long = 0, val bytes: Long = 0) {
    operator fun plus(other: TrafficCount): TrafficCount =
        TrafficCount(packets + other.packets, bytes + other.bytes)

    companion object {
        val ZERO = TrafficCount()
    }
}

/**
 * The blocked attempts counted so far for the active tunnel.
 *
 * [perPackage] holds one entry per unambiguous package. Anything the platform cannot attribute —
 * a shared UID, a non-TCP/UDP packet, or a device below API 29 — lands in [unknown], so a byte
 * is never guessed onto an app it may not belong to.
 */
data class BlockedTrafficSnapshot(
    val perPackage: Map<String, TrafficCount> = emptyMap(),
    val unknown: TrafficCount = TrafficCount.ZERO,
) {
    val totalPackets: Long get() = perPackage.values.sumOf { it.packets } + unknown.packets
    val totalBytes: Long get() = perPackage.values.sumOf { it.bytes } + unknown.bytes
}

/** Returns a copy of [this] with one dropped packet of [bytes] bytes added to [packageName]. */
fun BlockedTrafficSnapshot.count(packageName: String?, bytes: Int): BlockedTrafficSnapshot {
    val increment = TrafficCount(packets = 1, bytes = bytes.toLong())
    return if (packageName == null) {
        copy(unknown = unknown + increment)
    } else {
        val updated = (perPackage[packageName] ?: TrafficCount.ZERO) + increment
        copy(perPackage = perPackage + (packageName to updated))
    }
}

/**
 * The same counting as [count], without the copy.
 *
 * The tunnel reads thousands of packets a second, and [count] rebuilds the whole map for each one:
 * with a few hundred blocked apps that is O(apps) allocation per packet, which measured as a third
 * of a CPU core and a hundred thousand page faults a minute on a real device while the phone was
 * offline and every blocked app was retrying. This keeps the tally mutable and hands out an
 * immutable [snapshot] only when the screen or the notification asks for one.
 */
class BlockedTrafficAccumulator {

    /** Mutable on purpose: a data-class `plus` per packet is two allocations on the hot path. */
    private class Tally {
        var packets: Long = 0
        var bytes: Long = 0
    }

    private val perPackage = HashMap<String, Tally>()
    private val unknown = Tally()

    /** [bytes] is the whole IP packet, headers included, exactly as [count] would add it. */
    fun add(packageName: String?, bytes: Int) {
        val tally = if (packageName == null) unknown else perPackage.getOrPut(packageName) { Tally() }
        tally.packets++
        tally.bytes += bytes.toLong()
    }

    fun snapshot(): BlockedTrafficSnapshot = BlockedTrafficSnapshot(
        perPackage = perPackage.mapValues { (_, tally) ->
            TrafficCount(packets = tally.packets, bytes = tally.bytes)
        },
        unknown = TrafficCount(packets = unknown.packets, bytes = unknown.bytes),
    )

    fun reset() {
        perPackage.clear()
        unknown.packets = 0
        unknown.bytes = 0
    }
}
