package dev.youer.light.mixin;

import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value=ClientboundLightUpdatePacketData.class, priority=500)
abstract class PacketLight {}
