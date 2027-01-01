import dev.youer.light.PalettePatch;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.InflaterInputStream;
import java.lang.management.ManagementFactory;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;
import net.minecraft.core.IdMapper;
import net.minecraft.nbt.*;
import net.minecraft.world.level.chunk.PalettedContainer;

/** Compare actual pack() output on a local region without launching the game.
 * Only block palette indices and packed words are hashed. No NBT is exported.
 */
public class CheckPalette {
    static void instrument(Path output) throws Exception {
        String name = "net/minecraft/world/level/chunk/PalettedContainer.class";
        ClassNode node = new ClassNode();
        try (InputStream input = ClassLoader.getSystemResourceAsStream(name)) {
            new ClassReader(input).accept(node, 0);
        }
        if (!PalettePatch.apply(node)) throw new IllegalStateException("Unsupported packer");
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        Path dest = output.resolve(name);
        Files.createDirectories(dest.getParent());
        Files.write(dest, writer.toByteArray());
    }

    public static void main(String[] args) throws Exception {
        if (args[0].equals("patch")) {
            instrument(Path.of(args[1]));
            return;
        }
        var meter = (com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
        var digest = MessageDigest.getInstance("SHA-256");
        var bytes = new DataOutputStream(new java.security.DigestOutputStream(OutputStream.nullOutputStream(), digest));
        var strategy = PalettedContainer.Strategy.SECTION_STATES;
        int sections = 0, multi = 0;
        long allocated = 0;
        try (var region = new RandomAccessFile(args[0], "r")) {
            for (int c = 0; c < 1024; c++) {
                region.seek(c*4L);
                int loc = region.readInt();
                if (loc == 0) continue;
                region.seek((loc >>> 8)*4096L);
                int len = region.readInt();
                if (len <= 1 || len + 4 > (loc & 255)*4096 || region.readUnsignedByte() != 2)
                    throw new IOException("Expected an internal zlib region entry");
                byte[] compressed = new byte[len-1];
                region.readFully(compressed);
                CompoundTag chunk;
                try (var in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(compressed)))) {
                    chunk = NbtIo.read(in, NbtAccounter.create(64L << 20));
                }
                for (Tag section : chunk.getList("sections", Tag.TAG_COMPOUND)) {
                    var blocks = ((CompoundTag)section).getCompound("block_states");
                    int size = blocks.getList("palette", Tag.TAG_COMPOUND).size();
                    if (size == 0) continue;
                    Object[] states = new Object[size];
                    IdMapper<Object> registry = new IdMapper<>();
                    for (int i = 0; i < size; i++) registry.add(states[i] = new Object());
                    var container = new PalettedContainer<>(registry, states[0], strategy);
                    if (size > 1) {
                        ++multi;
                        long[] words = blocks.getLongArray("data");
                        int bits = Math.max(4, Integer.SIZE - Integer.numberOfLeadingZeros(size-1));
                        int per = 64 / bits;
                        for (int j = 0; j < 4096; j++) {
                            int index = (int)(words[j/per] >>> ((j%per)*bits)) & ((1<<bits)-1);
                            container.set(j&15, j>>>8, (j>>>4)&15, states[index]);
                        }
                    }
                    long start = meter.getCurrentThreadAllocatedBytes();
                    var packed = container.pack(registry, strategy);
                    allocated += meter.getCurrentThreadAllocatedBytes() - start;
                    ++sections;
                    bytes.writeInt(packed.paletteEntries().size());
                    for (Object state : packed.paletteEntries()) bytes.writeInt(registry.getId(state));
                    bytes.writeBoolean(packed.storage().isPresent());
                    if (packed.storage().isPresent()) {
                        long[] data = packed.storage().orElseThrow().toArray();
                        bytes.writeInt(data.length);
                        for (long word : data) bytes.writeLong(word);
                    }
                }
            }
        }
        if (sections == 0 || multi == 0) throw new IOException("No block data");
        System.out.println("PACK " + sections + " " + multi + " " + HexFormat.of().formatHex(digest.digest()) + " " + allocated);
    }
}
