package dev.youer.light.mixin;

import dev.youer.light.Engine;
import dev.youer.light.patches.starlight.light.StarLightInterface;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.lighting.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(LevelLightEngine.class)
abstract class WorldLight implements Engine {
    @Unique private StarLightInterface youerLight;
    public StarLightInterface youer$getLight() { return youerLight; }

    @Inject(method="<init>", at=@At("RETURN"))
    private void attach(LightChunkGetter source, boolean block, boolean sky, CallbackInfo ci) {
        // Never attach to a plot's own light engine or to a modded subclass.
        if (getClass().equals(ThreadedLevelLightEngine.class) && source instanceof ServerChunkCache
                && source.getLevel() instanceof ServerLevel level) {
            youerLight = new StarLightInterface(source, sky, block, (LevelLightEngine)(Object)this);
            com.mojang.logging.LogUtils.getLogger().info("[Youer Light] Moonrise lighting on {}",level.dimension().location());
        }
    }

    @Inject(method="checkBlock",at=@At("HEAD"),cancellable=true)
    private void change(BlockPos pos, CallbackInfo ci) {
        if (youerLight!=null) { youerLight.blockChange(pos.immutable()); ci.cancel(); }
    }
    @Inject(method="hasLightWork",at=@At("HEAD"),cancellable=true)
    private void pending(CallbackInfoReturnable<Boolean> ci) {
        if (youerLight!=null) ci.setReturnValue(youerLight.hasUpdates());
    }
    @Inject(method="runLightUpdates",at=@At("HEAD"),cancellable=true)
    private void drain(CallbackInfoReturnable<Integer> ci) {
        if (youerLight!=null) {
            boolean work=youerLight.hasUpdates();
            youerLight.propagateChanges();
            ci.setReturnValue(work?1:0);
        }
    }
    @Inject(method="updateSectionStatus",at=@At("HEAD"),cancellable=true)
    private void section(SectionPos pos, boolean empty, CallbackInfo ci) {
        if (youerLight!=null) { youerLight.sectionChange(pos,empty); ci.cancel(); }
    }
    @Inject(method={"retainData","queueSectionData","setLightEnabled","propagateLightSources"},at=@At("HEAD"),cancellable=true)
    private void chunkOwnedData(CallbackInfo ci) {
        if (youerLight!=null) ci.cancel();
    }
    @Inject(method="getLayerListener",at=@At("HEAD"),cancellable=true)
    private void reader(LightLayer layer, CallbackInfoReturnable<LayerLightEventListener> ci) {
        if (youerLight!=null) ci.setReturnValue(layer==LightLayer.BLOCK?youerLight.getBlockReader():youerLight.getSkyReader());
    }
    @Inject(method="getRawBrightness",at=@At("HEAD"),cancellable=true)
    private void brightness(BlockPos pos,int ambient,CallbackInfoReturnable<Integer> ci) {
        if (youerLight!=null) ci.setReturnValue(youerLight.getRawBrightness(pos,ambient));
    }
    @Inject(method="lightOnInSection",at=@At("HEAD"),cancellable=true)
    private void ready(SectionPos pos,CallbackInfoReturnable<Boolean> ci) {
        if (youerLight!=null) {
            ChunkAccess chunk=youerLight.getAnyChunkNow(pos.x(),pos.z());
            ci.setReturnValue(chunk!=null && chunk.isLightCorrect());
        }
    }
}
