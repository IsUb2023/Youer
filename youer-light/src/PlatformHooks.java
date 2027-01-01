package dev.youer.light.common;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
public final class PlatformHooks {
    private static final PlatformHooks INSTANCE = new PlatformHooks();
    public static PlatformHooks get() { return INSTANCE; }
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getLightEmission(level,pos);
    }
    public Predicate<BlockState> maybeHasLightEmission() {
        return s -> s.hasDynamicLightEmission() || s.getLightEmission(EmptyBlockGetter.INSTANCE,BlockPos.ZERO)!=0;
    }
}
