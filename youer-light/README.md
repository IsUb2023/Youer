# Youer Light

Experimental server module for Youer 351b88c5, Minecraft 1.21.1 and NeoForge 21.1.262.
Build with JDK 21 or newer, Python 3 and Git. From this directory run

    bash build.sh /path/to/youer/libraries /path/to/Moonrise

Use a complete clone of https://github.com/Tuinity/Moonrise including
2eae1b1f7318907cd9b6552e59156f6dc619b6cc. The assembler reads only the pinned
tree. The Youer libraries directory must contain the installed server and mapped
Minecraft jars. Output is build/Youer-Light.jar for the dedicated server mods
directory. Do not combine with other lighting replacements.

The module builds the GPLv3 Moonrise Starlight sources, including block and sky
propagation, per-chunk storage and serialization. The assembly script adapts
the queue to a single consumer on the existing Youer lighting mailbox.
The regular PRE_UPDATE operation runs propagation. Youer retains its ticket
ordering and POST_UPDATE completion. This module does not include Moonrise
collision, explosion or chunk scheduler patches. Only the exact threaded
server light engine is selected. Other engines, including Sable plot engines,
keep their own light methods.

Use an isolated working world. A first load can relight chunks. The Starlight
serializer uses its own version marker and vanilla may relight data on removal.
A successful compilation does not establish compatibility or performance.

GPL-3.0-only. See the upstream Moonrise LICENSE.md included in the output
as LICENSE-Moonrise.md and the Youer license at the repository root.

## Optional server-wide chunk work

The new chunk hooks are off by default. Choose a mode before startup with a
JVM property, for example `-Dyouer.chunks=observe`. Keep the same world,
light engine, simulation distance, view distance and normal workload for
comparisons. The controls apply per ChunkMap and require no vehicle mod.

| Mode | Behavior |
| --- | --- |
| `off` | Skip the chunk mixins. |
| `observe` | Count unload activity and time main-thread waits. Preserve the original retry behavior. |
| `retry` | Also drop retries that no longer own a pending holder. Coalesce retries that are waiting for generation after a successful save future. |
| `adaptive` | Also give save-ready holders a short chance to be reclaimed by the normal ticket system. |

The retry queue checks up to 128 holders per world once per unload pass.
It hands work back to the original scheduler. Grace uses a separate cap of
64 holders per world and starts at two passes. Every 128 outcomes, at least
25% reuse adds one pass and less than 6.25% subtracts one (range 1–10).
An unload pass usually runs once per server tick. A reclaim counts only
when the same holder is actually removed from pending unloads for reuse.
At 85% used JVM heap or 2,000 pending holders the window drains and stops
admitting holders until heap use is at most 70% and the backlog is below
1,000. These are experimental limits. Used heap includes temporary garbage.
Overflow goes to the ordinary scheduler. A flush drains both queues and
bypasses deferral. No forced tickets, off-thread world mutations or changes
to the save format are introduced by the chunk hooks.

The separate `-Dyouer.light=false` startup property skips all Starlight
mixins, including serialization. Default is true. Do not switch light
engines in a running world. Keep the same engine for timing comparisons.

The log reports unload attempts, actual reclaims, retries and stale retries
every 600 passes with activity. Java Flight Recorder can capture two
events with a default 1 ms threshold.

* `youer.ChunkWait` covers managed waits in getChunk and getChunkFuture.
  Inspect the caller stack. Durations include tasks processed while waiting
  and can nest. They cannot be summed as main-thread idle time.
* `youer.ChunkLight` separates queue and execution time for the Starlight
  lightChunk PRE_UPDATE task. It does not cover every block light update.

Compare wait outliers with long ticks, GC pauses and changes in allocation
rate. A fall in allocated bytes alone does not establish a latency win.
The build checks call sites on the supplied server binaries, including the
version-specific synthetic retry method. Runtime mixin application,
persistence at shutdown, light correctness and performance require a real
server observation. This experiment retains Youer's existing asynchronous
read path and does not port Moonrise's chunk scheduler.

## Optional block palette buffer

The default is off. To opt in on this server build, set
`-Dyouer.paletteScratch=true` before launch. The setting is independent
of both the light engine and the unload modes. No client change is required.

The module examines the block palette packer during mixin application. It
recognizes the pinned allocation, unpack, remapping and bit-packing sites.
If the expected layout is absent, it leaves the method alone. An enabled
patch can reuse a 4,096-element array per packing thread. Only the exact
SimpleBitStorage and ZeroBitStorage types with that size are eligible.
Other implementations, biome palettes and nested invocations get fresh
arrays. After an exceptional exit that thread conservatively uses fresh
arrays. The output stream owns its packed words. This change keeps the
original locking, codec, palette ordering and serialization hooks.

To verify a build offline, supply the existing libraries and a local region
with internal zlib chunks. The comparison never writes to the region.

    bash check/compare.sh /path/to/youer/libraries /path/to/region.mca

The check compares palette indices, order, presence of data and every
packed word in two isolated JVMs. The byte counts measure allocations
within pack() only. The check does not exercise the full mod loader.

### Compatibility policy

Both NeoForge mods and Bukkit plugins must remain compatible. Keep an
optimization disabled for general use until checking the intended mod and
plugin set, normal startup, play, save and reload. Preserve plugin event
delivery, cancellation and ordering. Preserve mod hooks, custom storage,
world data and thread ownership. A structural guard cannot detect every
change made by a later transformer. Inspect the active configuration and
the startup log before attributing results to this option. Do not combine
it with another packer replacement without checking compatibility first.

## Optional empty unload set compaction

Our performance work targets many simultaneous trains and airships. Other Create features receive less testing. Mod and plugin compatibility remains a goal.

Use `-Dyouer.compactDrops=true` together with `-Dyouer.chunks=adaptive`. The default is off.
Iterator removal can leave a large hash table behind. In a quiet period of
about 200 passes the server can ask fastutil to trim an empty, unmodified
LongOpenHashSet to capacity for 256 keys. Only the outermost return from
normal unload processing can do this. No queued key is moved. A change in
capacity can change the iteration order of future batches.
The existing tick budget, generation checks, event paths and save hooks stay in place.
Observe, retry, save-all and world flushing do not perform compaction.

The log counts trim requests, including no-ops, and reports allocation failures.
Use the caller of LongOpenHashSet iterator samples to distinguish unload work
from other sets. Measure both server-thread cost and tick outliers with normal
traffic. This change does not guarantee a latency improvement.

## Optional traffic work in 0.5.0

This work targets smooth operation of many concurrent trains and zeppelins.
Other Create features have lower profiling priority. Mod and plugin compatibility
remains a goal. The three dedicated-server options default to off.

* `-Dyouer.tickCandidates=true` filters only the input to the ticking loop.
  After the same visible map survives a tick, keep its iteration order and
  exclude only exact vanilla holders with the unloaded future sentinel.
  Subclasses such as Sable plot holders and incomplete futures stay eligible.
  The original loop still gets the ticking chunk, shuffles, spawns and broadcasts.
  Invalidate on both ticking future assignments and visible map replacement.
  Keep off for integrations writing these fields outside the verified methods
  or replacing entries in the published visible map in place.
* `-Dyouer.packetLight=true` with this light engine uses the snapshot already
  copied under the Starlight reader lock. Only the original packet method shape
  qualifies. Unknown light readers retain their normal copy.
* `-Dyouer.lazyEntityIndex=true` avoids a typed section lookup only for
  provably empty results in empty or singleton storage. Live collections
  returned by the public find method retain their original semantics.

The traffic log counts view builds, cache hits and excluded iterations per
dimension over 1200 ticking passes. Light snapshots reused and empty lookups
avoided are server-wide cumulative counters. No broad performance claim is
implied. Design references from AsyncYouer, independently implemented for
this server's holder, lighting and entity APIs:

- https://github.com/resetsai/Youer/commit/2121301e89581e8c5f5df3598a82c6c2b316ceeb
- https://github.com/resetsai/Youer/commit/96c273c3849cc8c8620ec438cb076c032570e751
- https://github.com/resetsai/Youer/commit/41d8967b24c31f611352aac3ef554538f7d8c3cb
