package com.maknoon.mizan.core.domain.saver

import com.maknoon.mizan.core.domain.network.ResolvedNetwork

/**
 * Whether the blocking tunnel should be up for the current connection (6.4).
 *
 * The scope is the operator's decision and it belongs to the list, not to the app (docs/16 §5).
 * It defaults to [BlockScope.ALL]: a blocklist is an instruction, not a hint. This used to stand
 * down on every unmetered connection — which is every home and office Wi-Fi — so a blocked app
 * opened normally and the firewall looked broken while it was only obeying a rule nobody had
 * asked for.
 *
 * A disconnected device has nothing to block either way.
 */
fun shouldBlockTraffic(resolved: ResolvedNetwork, scope: BlockScope): Boolean =
    resolved.connected && scope.covers(resolved.transport)
