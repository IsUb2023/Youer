package dev.youer.light;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/**
 * Narrow bridge for the dedicated-server module. The packer allocates a primitive
 * array with NEWARRAY, which cannot be intercepted by a constructor redirect.
 * Only rewrite the verified local scratch path. Do not copy the serializer.
 */
public final class PalettePatch {
    private static final String PAL = "net/minecraft/world/level/chunk/PalettedContainer";
    private static final String STORAGE = "net/minecraft/util/BitStorage";
    private static final String HELPER = "dev/youer/light/PaletteScratch";
    private static final String RESULT = PAL + "RO$PackedData";

    private PalettePatch() {}

    public static boolean apply(ClassNode target) {
        if (!PAL.equals(target.name)) return false;
        for (MethodNode m : target.methods) {
            if (m.name.equals("pack") && m.desc.equals("(Lnet/minecraft/core/IdMap;L" + PAL
                    + "$Strategy;)L" + RESULT + ";")) return patch(m.instructions);
        }
        return false;
    }

    private static boolean patch(InsnList code) {
        List<AbstractInsnNode> ops = new ArrayList<>();
        int start = -1, finish = -1;
        for (AbstractInsnNode n : code) {
            if (n.getOpcode() < 0) continue;
            if (n.getOpcode() == NEWARRAY) {
                if (start >= 0 || ((IntInsnNode)n).operand != T_INT) return false;
                start = ops.size();
            }
            if (n.getOpcode() == NEW && RESULT.equals(((TypeInsnNode)n).desc)) {
                if (finish >= 0) return false;
                finish = ops.size();
            }
            ops.add(n);
        }
        // Do not touch third-party hooks or a changed branch layout in the scratch lifetime.
        int[] expected = {
            NEWARRAY, ASTORE, ALOAD, GETFIELD, GETFIELD, ALOAD, INVOKEINTERFACE,
            ALOAD, ALOAD, ALOAD, INVOKEDYNAMIC, INVOKESTATIC,
            ALOAD, ALOAD, ALOAD, INVOKEVIRTUAL, INVOKEVIRTUAL, ISTORE, ILOAD, IFEQ,
            NEW, DUP, ILOAD, ILOAD, ALOAD, INVOKESPECIAL, ASTORE, ALOAD, INVOKEVIRTUAL,
            INVOKESTATIC, INVOKESTATIC, ASTORE, GOTO, INVOKESTATIC, ASTORE
        };
        if (start < 0 || finish - start != expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if (ops.get(start+i).getOpcode() != expected[i]) return false;
        }
        if (!((FieldInsnNode)ops.get(start+4)).name.equals("storage")) return false;
        if (!(ops.get(start+1) instanceof VarInsnNode store) || store.getOpcode() != ASTORE
                || !(ops.get(start+2) instanceof VarInsnNode self) || self.getOpcode() != ALOAD || self.var != 0
                || !(ops.get(start+3) instanceof FieldInsnNode data) || data.getOpcode() != GETFIELD
                || !data.owner.equals(PAL) || !data.name.equals("data")
                || !(ops.get(start+4) instanceof FieldInsnNode field) || field.getOpcode() != GETFIELD
                || !field.owner.equals(PAL+"$Data") || !field.desc.equals("L"+STORAGE+";")
                || !(ops.get(start+5) instanceof VarInsnNode array) || array.getOpcode()!=ALOAD || array.var!=store.var
                || !(ops.get(start+6) instanceof MethodInsnNode call) || call.getOpcode()!=INVOKEINTERFACE
                || !call.owner.equals(STORAGE) || !call.name.equals("unpack") || !call.desc.equals("([I)V")) return false;

        // Both uses are eager. Refuse a changed packer if the temporary can escape.
        int reads = 0;
        for (int i = start+7; i < ops.size(); ++i) {
            if (!(ops.get(i) instanceof VarInsnNode v) || v.var != store.var) continue;
            if (i >= finish || v.getOpcode() != ALOAD) return false;
            if (++reads == 1) {
                if (i+4 >= finish || !(ops.get(i+1) instanceof VarInsnNode obj) || obj.getOpcode() != ALOAD || obj.var != 0
                        || !(ops.get(i+2) instanceof VarInsnNode pal) || pal.getOpcode() != ALOAD
                        || !(ops.get(i+3) instanceof InvokeDynamicInsnNode)
                        || !(ops.get(i+4) instanceof MethodInsnNode swap) || !swap.owner.equals(PAL)
                        || !swap.name.equals("swapPalette") || !swap.desc.equals("([ILjava/util/function/IntUnaryOperator;)V")) return false;
            } else if (reads != 2 || !(ops.get(i+1) instanceof MethodInsnNode bits)
                    || !bits.owner.equals("net/minecraft/util/SimpleBitStorage")
                    || !bits.name.equals("<init>") || !bits.desc.equals("(II[I)V")) return false;
        }
        if (reads != 2) return false;
        for (AbstractInsnNode n = ops.get(start); n != call; n = n.getNext()) {
            if (n instanceof FrameNode || n instanceof JumpInsnNode) return false;
        }
        // Keep the size on the stack and pass the exact storage to the helper.
        code.remove(ops.get(start));
        code.remove(store);
        code.remove(array);
        code.insert(call, store);
        code.set(call, new MethodInsnNode(INVOKESTATIC, HELPER, "unpack", "(IL"+STORAGE+";)[I", false));
        // The JVM has already chopped the temporary's local at this join point.
        code.insertBefore(ops.get(finish), new MethodInsnNode(INVOKESTATIC, HELPER, "release", "()V", false));
        return true;
    }
}
