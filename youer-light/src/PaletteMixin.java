package dev.youer.light.mixin;

import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;

/** Selects only PalettedContainer for Selection.preApply. */
@Mixin(value = PalettedContainer.class, priority = 500)
abstract class PaletteMixin {}
