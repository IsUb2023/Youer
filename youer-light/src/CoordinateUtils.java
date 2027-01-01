package dev.youer.light.common.util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
public final class CoordinateUtils {
    public static long getChunkKey(BlockPos p) { return ChunkPos.asLong(p.getX()>>4,p.getZ()>>4); }
    public static long getChunkKey(SectionPos p) { return ChunkPos.asLong(p.x(),p.z()); }
    public static long getChunkKey(int x,int z) { return ChunkPos.asLong(x,z); }
    public static int getChunkX(long k) { return (int)k; }
    public static int getChunkZ(long k) { return (int)(k>>>32); }
}
