package com.maknoon.mizan.core.domain.saver

private const val IPPROTO_TCP = 6
private const val IPPROTO_UDP = 17

/**
 * One IP packet read from the blocking-only tunnel, reduced to the fields the counter needs.
 *
 * [protocol] is the IPv4 protocol / IPv6 next-header value (TCP = 6, UDP = 17). [sourcePort] and
 * [destinationPort] are meaningful only for TCP and UDP; for any other protocol they are -1 and
 * the packet can only be counted as unknown. [byteCount] is the full IP packet size including
 * headers, as declared by the packet itself.
 */
data class ParsedIpPacket(
    val protocol: Int,
    val sourceAddress: ByteArray,
    val destinationAddress: ByteArray,
    val sourcePort: Int,
    val destinationPort: Int,
    val byteCount: Int,
)

/**
 * A reusable parse target for the tunnel's read loop.
 *
 * The packet loop handles thousands of packets a second, so it must not allocate one object and
 * two address arrays per packet the way [parseIpPacket] does. Addresses stay as offsets into the
 * read buffer; only a cache miss copies them, once, to build the socket address the platform
 * needs.
 */
class IpPacketFields {
    var protocol: Int = 0
    var sourceOffset: Int = 0
    var destinationOffset: Int = 0
    var addressLength: Int = 0
    var sourcePort: Int = -1
    var destinationPort: Int = -1
    var byteCount: Int = 0
}

/**
 * Parses [length] bytes of [bytes] into [out] without allocating.
 *
 * Returns false for anything that is not a well-formed IPv4/IPv6 packet, which the caller counts
 * as unknown.
 */
fun parseIpPacketInto(bytes: ByteArray, length: Int, out: IpPacketFields): Boolean {
    if (length <= 0) return false
    return when ((bytes[0].toInt() shr 4) and 0xF) {
        4 -> parseIpv4Into(bytes, length, out)
        6 -> parseIpv6Into(bytes, length, out)
        else -> false
    }
}

private fun parseIpv4Into(bytes: ByteArray, length: Int, out: IpPacketFields): Boolean {
    if (length < 20) return false
    val headerLength = (bytes[0].toInt() and 0xF) * 4
    if (headerLength < 20 || headerLength > length) return false
    val totalLength = u16(bytes, 2)
    if (totalLength < headerLength) return false
    out.protocol = bytes[9].toInt() and 0xFF
    out.sourceOffset = 12
    out.destinationOffset = 16
    out.addressLength = 4
    if (out.protocol == IPPROTO_TCP || out.protocol == IPPROTO_UDP) {
        if (headerLength + 4 > length) return false
        out.sourcePort = u16(bytes, headerLength)
        out.destinationPort = u16(bytes, headerLength + 2)
    } else {
        out.sourcePort = -1
        out.destinationPort = -1
    }
    out.byteCount = minOf(totalLength, length)
    return true
}

private fun parseIpv6Into(bytes: ByteArray, length: Int, out: IpPacketFields): Boolean {
    if (length < 40) return false
    val payloadLength = u16(bytes, 4)
    out.protocol = bytes[6].toInt() and 0xFF
    out.sourceOffset = 8
    out.destinationOffset = 24
    out.addressLength = 16
    // Extension headers are left in place: their bytes still count, but without a TCP/UDP header
    // at offset 40 the packet has no ports and is counted as unknown rather than misattributed.
    if (out.protocol == IPPROTO_TCP || out.protocol == IPPROTO_UDP) {
        if (40 + 4 > length) return false
        out.sourcePort = u16(bytes, 40)
        out.destinationPort = u16(bytes, 42)
    } else {
        out.sourcePort = -1
        out.destinationPort = -1
    }
    out.byteCount = minOf(40 + payloadLength, length)
    return true
}

/**
 * Parses [length] bytes of [bytes] as one IPv4 or IPv6 packet.
 *
 * Returns null for anything that is not a well-formed IPv4/IPv6 packet. The tunnel only ever
 * delivers IP packets, so a null here means the read cannot be trusted rather than a counter
 * error, and the caller counts those bytes as unknown.
 */
fun parseIpPacket(bytes: ByteArray, length: Int): ParsedIpPacket? {
    val fields = IpPacketFields()
    if (!parseIpPacketInto(bytes, length, fields)) return null
    return ParsedIpPacket(
        protocol = fields.protocol,
        sourceAddress = bytes.copyOfRange(
            fields.sourceOffset,
            fields.sourceOffset + fields.addressLength,
        ),
        destinationAddress = bytes.copyOfRange(
            fields.destinationOffset,
            fields.destinationOffset + fields.addressLength,
        ),
        sourcePort = fields.sourcePort,
        destinationPort = fields.destinationPort,
        byteCount = fields.byteCount,
    )
}

private fun u16(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
