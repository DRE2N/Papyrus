package de.erethon.papyrus.world;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingMobSnapshot;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import org.bukkit.support.RegistryHelper;
import org.bukkit.support.environment.VanillaFeature;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A worker searches with a snapshot of the mob and has no Mob at all. The search with the live mob is the reference: both must
 * find the same nodes on the same terrain. This guards the replacement of the mob by its snapshot in WalkNodeEvaluator.
 * <p>
 * If this fails with a NullPointerException on the worker, some code in the evaluator still reads this.mob.
 */
@VanillaFeature
class AsyncPathEqualityTest {
    private static final int SIZE = 32; // blocks on every axis, two sections high
    private static final int FLOOR = 3;
    private static final int GROUND = FLOOR + 1; // where a mob stands

    @Test
    void flatGround() {
        Terrain terrain = new Terrain();
        Path path = assertSamePath(terrain, mob(4.5, GROUND, 4.5, true, false), new BlockPos(20, GROUND, 12));
        assertTrue(path.canReach());
    }

    @Test
    void stepUp() {
        Terrain terrain = new Terrain();
        terrain.fill(10, GROUND, 0, SIZE - 1, GROUND, SIZE - 1, Blocks.STONE.defaultBlockState());
        assertSamePath(terrain, mob(4.5, GROUND, 4.5, true, false), new BlockPos(20, GROUND + 1, 12));
    }

    @Test
    void aroundAWallAndAFence() {
        Terrain terrain = new Terrain();
        terrain.fill(10, GROUND, 0, 10, GROUND + 2, 20, Blocks.STONE.defaultBlockState());
        terrain.fill(16, GROUND, 8, 16, GROUND, SIZE - 1, Blocks.OAK_FENCE.defaultBlockState());
        assertSamePath(terrain, mob(4.5, GROUND, 4.5, true, false), new BlockPos(24, GROUND, 6));
    }

    @Test
    void throughADoor() {
        Terrain terrain = new Terrain();
        terrain.fill(10, GROUND, 0, 10, GROUND + 2, SIZE - 1, Blocks.STONE.defaultBlockState());
        terrain.set(10, GROUND, 8, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        terrain.set(10, GROUND + 1, 8, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        assertSamePath(terrain, mob(4.5, GROUND, 4.5, true, false), new BlockPos(20, GROUND, 8));
    }

    @Test
    void floatingInAPool() {
        BlockState water = Blocks.WATER.defaultBlockState();
        assertTrue(water.getFluidState().is(FluidTags.ENTITY_FLOATABLE), "Fluid tags are not loaded, this test would not reach the float branch");
        Terrain terrain = new Terrain();
        terrain.fill(8, FLOOR - 2, 3, 13, FLOOR - 2, 8, Blocks.STONE.defaultBlockState());
        terrain.fill(8, FLOOR - 1, 3, 13, FLOOR, 8, water);
        // Feet in the lower water block, so the start has to climb to the surface
        Path path = assertSamePath(terrain, mob(10.5, FLOOR - 0.5, 5.5, false, true), new BlockPos(20, GROUND, 5));
        assertEquals(FLOOR, path.getNode(0).y, "A floating mob starts in the topmost water block");
    }

    private static Path assertSamePath(final Terrain terrain, final Mob mob, final BlockPos target) {
        PathNavigationRegion region = terrain.region();
        Path live = finder().findPath(region, mob, Set.of(target), 48.0F, 1, 1.0F);
        PathfindingMobSnapshot snapshot = PathfindingMobSnapshot.capture(mob);
        // On another thread and without the mob, as AsyncPathfinding does it
        Path worker = CompletableFuture.supplyAsync(() -> finder().findPath(region, snapshot, Set.of(target), 48.0F, 1, 1.0F)).join();
        assertNotNull(live, "The live search found no path, the fixture is broken");
        assertNotNull(worker, "The worker found no path");
        assertTrue(live.getNodeCount() > 1, "The fixture has to need more than one step");
        assertEquals(describe(live), describe(worker));
        assertEquals(live.canReach(), worker.canReach());
        return worker;
    }

    private static PathFinder finder() {
        WalkNodeEvaluator evaluator = new WalkNodeEvaluator();
        evaluator.setCanPassDoors(true);
        evaluator.setCanOpenDoors(true);
        evaluator.setCanFloat(true);
        return new PathFinder(evaluator, 768);
    }

    private static List<String> describe(final Path path) {
        return path.nodes.stream().map(node -> node.x + " " + node.y + " " + node.z + " " + node.type).toList();
    }

    /** A zombie-sized mob. Only what the search reads is answered. */
    private static Mob mob(final double x, final double y, final double z, final boolean onGround, final boolean inWater) {
        Mob mob = mock(Mob.class);
        when(mob.getX()).thenReturn(x);
        when(mob.getY()).thenReturn(y);
        when(mob.getZ()).thenReturn(z);
        when(mob.blockPosition()).thenReturn(BlockPos.containing(x, y, z));
        when(mob.getBoundingBox()).thenReturn(new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + 1.95, z + 0.3));
        when(mob.getBbWidth()).thenReturn(0.6F);
        when(mob.getBbHeight()).thenReturn(1.95F);
        when(mob.maxUpStep()).thenReturn(0.6F);
        when(mob.getMaxFallDistance()).thenReturn(3);
        when(mob.onGround()).thenReturn(onGround);
        when(mob.isInWater()).thenReturn(inWater);
        when(mob.getMainHandItem()).thenReturn(ItemStack.EMPTY);
        when(mob.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(mob.getPathfindingMalus(any(PathType.class))).thenAnswer(call -> call.<PathType>getArgument(0).getMalus());
        return mob;
    }

    /** A stone floor of one layer with nothing on it. Blocks are placed before the region is taken. */
    private static final class Terrain {
        private final PalettedContainerFactory factory = PalettedContainerFactory.create(RegistryHelper.registryAccess());
        private final Map<Long, LevelChunkSection[]> chunks = new HashMap<>();

        Terrain() {
            this.fill(0, FLOOR, 0, SIZE - 1, FLOOR, SIZE - 1, Blocks.STONE.defaultBlockState());
        }

        void fill(final int minX, final int minY, final int minZ, final int maxX, final int maxY, final int maxZ, final BlockState state) {
            for (int x = minX; x <= maxX; x++) for (int y = minY; y <= maxY; y++) for (int z = minZ; z <= maxZ; z++) {
                this.set(x, y, z, state);
            }
        }

        void set(final int x, final int y, final int z, final BlockState state) {
            this.sections(x >> 4, z >> 4)[y >> 4].setBlockState(x & 15, y & 15, z & 15, state);
        }

        private LevelChunkSection[] sections(final int chunkX, final int chunkZ) {
            return this.chunks.computeIfAbsent(ChunkPos.pack(chunkX, chunkZ), key -> {
                LevelChunkSection[] sections = new LevelChunkSection[SIZE >> 4];
                for (int i = 0; i < sections.length; i++) {
                    sections[i] = new LevelChunkSection(this.factory, null, new ChunkPos(chunkX, chunkZ), i);
                }
                return sections;
            });
        }

        PathNavigationRegion region() {
            ChunkSource source = mock(ChunkSource.class);
            for (int chunkX = 0; chunkX < SIZE >> 4; chunkX++) for (int chunkZ = 0; chunkZ < SIZE >> 4; chunkZ++) {
                LevelChunkSection[] sections = this.sections(chunkX, chunkZ);
                LevelChunk chunk = mock(LevelChunk.class);
                when(chunk.getSectionIndexFromSectionY(anyInt())).thenAnswer(call -> call.<Integer>getArgument(0));
                when(chunk.getSection(anyInt())).thenAnswer(call -> sections[call.<Integer>getArgument(0)]);
                when(source.getChunkNow(chunkX, chunkZ)).thenReturn(chunk);
            }
            Level level = mock(Level.class);
            when(level.getWorldBorder()).thenReturn(new WorldBorder());
            when(level.getMinY()).thenReturn(0);
            when(level.getHeight()).thenReturn(SIZE);
            when(level.getMinSectionY()).thenReturn(0);
            when(level.getMaxSectionY()).thenReturn((SIZE >> 4) - 1);
            when(level.getChunkSource()).thenReturn(source);
            return new PathNavigationRegion(level, BlockPos.ZERO, new BlockPos(SIZE - 1, SIZE - 1, SIZE - 1));
        }
    }
}
