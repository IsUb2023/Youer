package dev.youer.light;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Choose the engine, chunk hooks and palette scratch at startup, before any world is opened. */
public final class Selection implements IMixinConfigPlugin {
    private static final boolean LIGHT = Boolean.parseBoolean(System.getProperty("youer.light", "true"));
    public static final String MODE = System.getProperty("youer.chunks", "off");
    public static final boolean ADAPTIVE = MODE.equals("adaptive");
    public static final boolean COMPACT_DROPS = ADAPTIVE && Boolean.getBoolean("youer.compactDrops");
    public static final boolean OPTIMIZE = ADAPTIVE || MODE.equals("retry");

    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith(".CandidateMap") || mixin.endsWith(".CandidateHolder")
            || mixin.endsWith(".TickView")) return Boolean.getBoolean("youer.tickCandidates");
        if (mixin.endsWith(".SectionTypes") || mixin.endsWith(".SectionLookup"))
            return Boolean.getBoolean("youer.lazyEntityIndex");
        if (mixin.endsWith(".PacketLight")) return LIGHT && Boolean.getBoolean("youer.packetLight");
        if (mixin.endsWith(".PaletteMixin")) return Boolean.getBoolean("youer.paletteScratch");
        if (mixin.endsWith(".UnloadMixin") || mixin.endsWith(".WaitMixin")) {
            return OPTIMIZE || MODE.equals("observe");
        }
        return LIGHT;
    }
    @Override public void onLoad(String name) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> own, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String t, ClassNode c, String m, IMixinInfo i) {
        if (m.endsWith(".PacketLight")) {
            boolean applied = PacketLightPatch.apply(c);
            System.getLogger("Youer Light").log(System.Logger.Level.INFO,
                applied ? "Private light snapshots enabled" : "Unrecognised light packet, keeping original");
        }
        if (m.endsWith(".PaletteMixin")) {
            boolean applied = PalettePatch.apply(c);
            System.getLogger("Youer Light").log(System.Logger.Level.INFO,
                applied ? "Palette scratch enabled" : "Unrecognised packer, keeping the original implementation");
        }
    }
    @Override public void postApply(String t, ClassNode c, String m, IMixinInfo i) {}
}
