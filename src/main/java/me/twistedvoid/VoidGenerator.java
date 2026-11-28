package me.twistedvoid;

import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

public final class VoidGenerator extends ChunkGenerator {
    private final double density;
    private volatile ArmShapes shapes;
    private volatile long shapesSeed;

    public VoidGenerator(double density) { this.density = density; }

    @Override
    public void generateNoise(WorldInfo world, Random random, int chunkX, int chunkZ, ChunkData data) {
        ArmShapes s = shapes;
        if (s == null || shapesSeed != world.getSeed()) {
            s = new ArmShapes(world.getSeed(), density);
            shapesSeed = world.getSeed();
            shapes = s;
        }
        s.generate(chunkX, chunkZ, data.getMinHeight(), data.getMaxHeight(),
                (x, y, z, kind) -> data.setBlock(x & 15, y, z & 15, material(kind, x, y, z)));
    }

    private static Material material(ArmShapes.Kind kind, int x, int y, int z) {
        int n = Math.floorMod((x * 73428767) ^ (y * 912931) ^ (z * 423287), 100);
        return switch (kind) {
            case FLESH -> n < 70 ? Material.BLACKSTONE : n < 92 ? Material.DEEPSLATE : Material.SOUL_SOIL;
            case BONE_DARK -> n < 75 ? Material.BASALT : n < 96 ? Material.SMOOTH_BASALT : Material.COAL_BLOCK;
            case ROT -> n < 65 ? Material.SCULK : n < 99 ? Material.DEEPSLATE : Material.CRYING_OBSIDIAN;
            case CLAW -> n < 60 ? Material.TUFF : Material.BONE_BLOCK;
        };
    }

    @Override public boolean shouldGenerateCaves() { return false; }
    @Override public boolean shouldGenerateDecorations() { return false; }
    @Override public boolean shouldGenerateMobs() { return false; }
    @Override public boolean shouldGenerateStructures() { return false; }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, 0.5, ArmShapes.SPAWN_Y + 2, 0.5);
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo world) {
        return new BiomeProvider() {
            @Override public Biome getBiome(WorldInfo info, int x, int y, int z) { return Biome.BASALT_DELTAS; }
            @Override public List<Biome> getBiomes(WorldInfo info) { return List.of(Biome.BASALT_DELTAS); }
        };
    }
}
