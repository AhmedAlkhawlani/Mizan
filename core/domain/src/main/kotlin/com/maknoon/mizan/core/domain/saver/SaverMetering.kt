package com.maknoon.mizan.core.domain.saver

import com.maknoon.mizan.core.domain.network.ResolvedNetwork

/**
 * Whether a tunnel is worth having right now.
 *
 * One question, one answer: is anything connected. A list applies on every network, so there is
 * no transport to compare against — and when nothing is connected there is nothing to block, so
 * the tunnel closes instead of swallowing packets for apps that would retry into it forever.
 */
fun shouldBlockTraffic(resolved: ResolvedNetwork): Boolean = resolved.connected
