package dev.youer.light;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Only a recognised packet builder may consume an already isolated light snapshot. */
public final class PacketLightPatch {
    private static final String LAYER = "net/minecraft/world/level/chunk/DataLayer";
    private static final String LIGHT = "net/minecraft/world/level/lighting/";
    private static final String READER = LIGHT + "LayerLightEventListener";
    private static final String UTILITY = "dev/youer/light/patches/starlight/light/StarLightInterface";

    private PacketLightPatch() {}

    public static boolean apply(ClassNode owner) {
        if (!owner.name.equals("net/minecraft/network/protocol/game/ClientboundLightUpdatePacketData"))
            return false;
        for (MethodNode m : owner.methods) {
            if (!m.name.equals("prepareSectionData") || !m.desc.equals(
                "(Lnet/minecraft/world/level/ChunkPos;L" + LIGHT + "LevelLightEngine;"
                + "Lnet/minecraft/world/level/LightLayer;ILjava/util/BitSet;Ljava/util/BitSet;Ljava/util/List;)V"))
                continue;
            List<AbstractInsnNode> code = new ArrayList<>();
            for (var n : m.instructions) if (n.getOpcode() >= 0) code.add(n);
            int[] ops = { ALOAD, ALOAD, INVOKEVIRTUAL, ALOAD, ALOAD, INVOKEVIRTUAL, ILOAD, IADD,
                INVOKESTATIC, INVOKEINTERFACE, ASTORE, ALOAD, IFNULL, ALOAD, INVOKEVIRTUAL, IFEQ,
                ALOAD, ILOAD, INVOKEVIRTUAL, GOTO, ALOAD, ILOAD, INVOKEVIRTUAL, ALOAD, ALOAD,
                INVOKEVIRTUAL, INVOKEVIRTUAL, INVOKEINTERFACE, POP, RETURN };
            if (code.size() != ops.length) return false;
            for (int i=0; i<ops.length; ++i) if (code.get(i).getOpcode()!=ops[i]) return false;
            if (!call(code.get(2), LIGHT + "LevelLightEngine", "getLayerListener",
                    "(Lnet/minecraft/world/level/LightLayer;)L" + READER + ";")
                || !call(code.get(9), READER, "getDataLayerData",
                    "(Lnet/minecraft/core/SectionPos;)L" + LAYER + ";")
                || !call(code.get(14), LAYER, "isEmpty", "()Z")
                || !call(code.get(25), LAYER, "copy", "()L" + LAYER + ";")
                || !call(code.get(26), LAYER, "getData", "()[B")) return false;
            int layer = ((VarInsnNode)code.get(10)).var;
            for (int use : new int[]{11,13,24})
                if (((VarInsnNode)code.get(use)).var != layer) return false;
            // Keep the actual reader. A second lookup could select a different provider.
            int reader = m.maxLocals++;
            InsnList save = new InsnList();
            save.add(new InsnNode(DUP));
            save.add(new VarInsnNode(ASTORE, reader));
            m.instructions.insert(code.get(2), save);
            m.instructions.insertBefore(code.get(25), new VarInsnNode(ALOAD, reader));
            m.instructions.set(code.get(25), new MethodInsnNode(INVOKESTATIC, UTILITY, "packetCopy",
                "(L" + LAYER + ";L" + READER + ";)L" + LAYER + ";", false));
            m.maxStack++;
            return true;
        }
        return false;
    }

    private static boolean call(AbstractInsnNode insn, String owner, String name, String desc) {
        return insn instanceof MethodInsnNode m && owner.equals(m.owner)
            && name.equals(m.name) && desc.equals(m.desc);
    }
}
