package dev.youer.light;
import dev.youer.light.patches.starlight.light.StarLightInterface;
import net.minecraft.server.level.ServerLevel;
public interface Engine {
    StarLightInterface youer$getLight();
    static boolean active(ServerLevel level) {
        return ((Engine)(Object)level.getChunkSource().getLightEngine()).youer$getLight()!=null;
    }
}
