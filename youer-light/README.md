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
