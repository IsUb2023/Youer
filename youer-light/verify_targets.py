"""Check the dedicated server call sites offline, before installing a build."""
import re
import subprocess
import sys


def disassemble(name):
    return subprocess.check_output(
        ["javap", "-c", "-p", "-classpath", sys.argv[1], "net.minecraft.server.level." + name],
        text=True,
    )


def method(code, name):
    bodies = [part for part in code.split("\n\n")
              if re.search(r"\b" + re.escape(name) + r"\(", part.split("\n")[0])]
    if len(bodies) != 1:
        raise SystemExit(f"Expected one {name} method, got {len(bodies)}")
    return bodies[0]


def require_call(code, name, call):
    body = method(code, name)
    if body.count(call) != 1:
        raise SystemExit(f"Unexpected {name} call site for {call}")
    return body


chunk_map = disassemble("ChunkMap")
cache = disassemble("ServerChunkCache")
executor = disassemble("ServerChunkCache$MainThreadExecutor")
if "extends net.minecraft.util.thread.BlockableEventLoop" not in executor:
    raise SystemExit("Unexpected main thread executor type")
for entry in ("getChunk", "getChunkFuture"):
    require_call(cache, entry, "ServerChunkCache$MainThreadExecutor.managedBlock:(Ljava/util/function/BooleanSupplier;)V")

unload = "scheduleUnload:(JLnet/minecraft/server/level/ChunkHolder;)V"
require_call(chunk_map, "saveAllChunks", "processUnloads:(Ljava/util/function/BooleanSupplier;)V")
require_call(chunk_map, "processUnloads", unload)
retry = require_call(chunk_map, "lambda$scheduleUnload$12", unload)
if not (0 <= retry.find("isReadyForSaving:") < retry.find(unload) < retry.find("remove:(JLjava/lang/Object;)Z")):
    raise SystemExit("Re-check the unload retry and ownership protocol")
reclaim = require_call(chunk_map, "updateChunkScheduling",
                       "Long2ObjectLinkedOpenHashMap.remove:(J)Ljava/lang/Object;")
if "pendingUnloads:" not in reclaim:
    raise SystemExit("Re-check the holder reclaim path")
print("Checked the Youer unload, reclaim, flush and main-thread wait targets.")

drop = require_call(chunk_map, "processUnloads", "LongSet.iterator:()Lit/unimi/dsi/fastutil/longs/LongIterator;")
if not (0 <= drop.find("Field toDrop:Lit/unimi/dsi/fastutil/longs/LongSet;") <
        drop.find("LongSet.iterator:") < drop.find("LongIterator.nextLong:()J") <
        drop.find("LongIterator.remove:()V")):
    raise SystemExit("Re-check the unload set and iterator")

# These sites are specific to the installed Youer server. Recheck them on rebases.
holders = disassemble("ChunkHolder")
future = "Field tickingChunkFuture:Ljava/util/concurrent/CompletableFuture;"
writes = [line for line in holders.splitlines() if "putfield" in line and future in line]
if len(writes) != 3 or method(holders, "updateFutures").count("putfield") < 2:
    raise SystemExit("Re-check ticking future assignment sites")
if sum("putfield" in l and future in l for l in method(holders, "updateFutures").splitlines()) != 2:
    raise SystemExit("Re-check future invalidation")
require_call(holders, "getTickingChunk", "getTickingChunkFuture:")
require_call(cache, "tickChunks", "ChunkMap.getChunks:")
require_call(cache, "tickChunks", "ChunkHolder.getTickingChunk:")
require_call(chunk_map, "getChunks", "Field visibleChunkMap:")
require_call(chunk_map, "promoteChunkMap", "Long2ObjectLinkedOpenHashMap.clone:")
print("Verified tick view and holder lifecycle.")
