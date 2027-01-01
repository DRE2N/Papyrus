package de.erethon.papyrus.world;

import ca.spottedleaf.moonrise.patches.collisions.CollisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.PathNavigationRegion.NavigationSection;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;

/** Tick-thread capture and commit; workers only receive immutable geometry, movement inputs and a mailbox. */
public final class MobMovementWorkers {
    private static final int THREADS = Math.clamp(Integer.getInteger("papyrus.movement.threads",
            Runtime.getRuntime().availableProcessors()/4), 1, 8);
    private static final int BATCH = 96;
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(THREADS, THREADS, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(256), Thread.ofPlatform().daemon().name("Papyrus movement ", 1).factory());
    private final List<Job> pending = new ArrayList<>();
    private final LongAdder solved = new LongAdder(), failures = new LongAdder();
    private long exact, envelopeHits, adjusted, fallback, shed, contactSkips, supports;

    public String statistics() {
        return "movement workers " + THREADS + ", queued batches " + POOL.getQueue().size() + ", solved " + solved.sum()
                + ", exact " + exact + ", envelope " + envelopeHits + ", adjusted " + adjusted + ", fallback " + fallback
                + ", supports " + supports + ", contact sweeps skipped " + contactSkips + ", deferred " + shed + ", worker failures " + failures.sum()
                + (failures.sum() == 0 ? "" : " (" + WorkerFailures.summary() + ")");
    }

    public static final class Mailbox {
        private volatile Plan plan;
        private volatile boolean busy;
    }
    private record Source(ChunkAccess owner, net.minecraft.world.level.chunk.LevelChunkSection live, long revision, NavigationSection section) {}
    record Terrain(AABB area, int x, int y, int z, int ny, int nz, Source[] sources,
                           VirtualTerrainProvider provider, boolean water, boolean lava) {
        boolean current(ServerLevel level, Mob mob) {
            var live = mob.getVirtualTerrainProvider();
            if (live != provider || live != null && !live.isValid()) return false;
            if (water != mob.canStandOnFluid(Fluids.WATER.defaultFluidState())
                    || lava != mob.canStandOnFluid(Fluids.LAVA.defaultFluidState())) return false;
            for (Source s : sources) {
                NavigationSection section = s.section;
                long k = section.key();
                if (level.getChunkIfLoadedImmediately(SectionPos.x(k), SectionPos.z(k)) != s.owner
                        || s.live.collisionRevision() != s.revision
                        || s.owner.getSection(s.owner.getSectionIndexFromSectionY(SectionPos.y(k))) != s.live
                        || !level.isPathNavigationSectionCurrent(section.validationSection())
                        || live != null && live.getSectionRevision(k) != section.virtualRevision()) return false;
            }
            return true;
        }
        BlockState state(int bx, int by, int bz) {
            int i = (((bx >> 4)-x)*ny+((by >> 4)-y))*nz+((bz >> 4)-z);
            return sources[i].section.getBlockState(bx, by, bz);
        }
    }

    record Geometry(Terrain terrain, List<AABB> boxes, List<AABB> uncertain, List<AABB> contacts, long[] owners) {}
    // Y resolves first. On a clear horizontal slab one worker solution covers a continuum of next-tick inputs.
    record Envelope(double down, double up, double radius) {
        Vec3 resolve(Vec3 v) {
            if (Math.abs(v.x)>radius || Math.abs(v.z)>radius || Math.abs(v.y)>radius) return null;
            double y=Math.clamp(v.y,down,up);
            return y==v.y ? v : new Vec3(v.x,y,v.z);
        }
    }
    private record Plan(Geometry geometry, AABB origin, Vec3 input, Vec3 clipped, Envelope envelope,
                        boolean grounded, float step, AABB supportedBox, Optional<BlockPos> support) {}
    private record Job(Mailbox slot, Terrain terrain, Geometry reusable, AABB box, Vec3 motion, boolean grounded, float step) {}

    public void prepare(ServerLevel level, Mob mob, Mailbox slot) {
        if (slot.busy || mob.isRemoved() || mob.noPhysics) return;
        if (pending.size() >= BATCH*192) { shed++; return; }
        AABB box = mob.getBoundingBox();
        Vec3 motion = mob.getDeltaMovement();
        if (!motion.isFinite()) return;
        AABB swept = box.expandTowards(motion);
        Plan last = slot.plan;
        Geometry reusable = last == null ? null : last.geometry;
        Terrain terrain;
        if (reusable != null && contains(reusable.terrain.area, swept) && reusable.terrain.current(level, mob)) {
            terrain = reusable.terrain;
            if (box.equals(last.origin) && motion.equals(last.input) && mob.onGround()==last.grounded && mob.maxUpStep()==last.step) return;
        } else {
            reusable = null;
            terrain = capture(level, mob, swept.inflate(0.75, Math.max(0.75, mob.maxUpStep()), 0.75));
            if (terrain == null) { slot.plan = null; return; }
        }
        slot.busy = true;
        pending.add(new Job(slot, terrain, reusable, box, motion, mob.onGround(), mob.maxUpStep()));
    }

    private static Terrain capture(ServerLevel level, Mob mob, AABB area) {
        // A packet teleport or very large scripted move must never cause unbounded capture or chunk loads.
        if (area.getXsize()*area.getYsize()*area.getZsize() > 512 || area.getYsize()>32) return null;
        var provider = mob.getVirtualTerrainProvider();
        if (provider != null && !provider.isValid()) return null;
        int x = (Mth.floor(area.minX-1e-7)-1)>>4, y = (Mth.floor(area.minY-1e-7)-1)>>4, z = (Mth.floor(area.minZ-1e-7)-1)>>4;
        int nx = ((Mth.floor(area.maxX+1e-7)+1)>>4)-x+1, ny = ((Mth.floor(area.maxY+1e-7)+1)>>4)-y+1;
        int nz = ((Mth.floor(area.maxZ+1e-7)+1)>>4)-z+1;
        if (y < level.getMinSectionY() || y+ny-1 > level.getMaxSectionY()) return null;
        Source[] data = new Source[nx*ny*nz];
        for (int i=0; i<nx; i++) for (int k=0; k<nz; k++) {
            var chunk = level.getChunkIfLoadedImmediately(x+i,z+k);
            if (chunk == null) return null;
            for (int j=0; j<ny; j++) {
                var section = provider == null ? level.getPathNavigationSection(chunk,y+j)
                        : level.getVirtualPathNavigationSection(chunk,y+j,provider);
                var liveSection = chunk.getSection(chunk.getSectionIndexFromSectionY(y+j));
                data[(i*ny+j)*nz+k] = new Source(chunk, liveSection, liveSection.collisionRevision(), section);
            }
        }
        return new Terrain(area,x,y,z,ny,nz,data,provider,mob.canStandOnFluid(Fluids.WATER.defaultFluidState()),
                mob.canStandOnFluid(Fluids.LAVA.defaultFluidState()));
    }

    public void flush() {
        if (pending.isEmpty()) return;
        for (int i=0; i<pending.size(); i+=BATCH) {
            var batch = List.copyOf(pending.subList(i, Math.min(i+BATCH,pending.size())));
            try {
                POOL.execute(() -> {
                    for (Job j : batch) {
                        try {
                            Geometry g = j.reusable == null ? geometry(j.terrain) : j.reusable;
                            Vec3 clipped = clip(g, j.box, j.motion, j.grounded, j.step);
                            AABB supportedBox = clipped == null ? j.box : j.box.move(clipped);
                            j.slot.plan = new Plan(g,j.box,j.motion,clipped,envelope(g,j.box),j.grounded,j.step,
                                    supportedBox, supportAt(g,supportedBox));
                            solved.increment();
                        } catch (RuntimeException ex) {
                            j.slot.plan = null;
                            WorkerFailures.report("Mob movement preparation", ex);
                            failures.increment();
                        } finally { j.slot.busy = false; }
                    }
                });
            } catch (RejectedExecutionException full) {
                shed += batch.size();
                batch.forEach(j -> j.slot.busy = false);
            }
        }
        pending.clear();
    }

    // Only inherit the cached empty-context shape if the block inherits the context-independent implementation.
    private static final ClassValue<Boolean> DYNAMIC_SHAPE = overrides("getCollisionShape", BlockBehaviour.class, 4);
    private static final ClassValue<Boolean> CONTACT_BLOCK = overrides("entityInside", BlockBehaviour.class, 6);
    private static final ClassValue<Boolean> CONTACT_ENTITY = overrides("onInsideBlock", net.minecraft.world.entity.Entity.class, 1);
    private static ClassValue<Boolean> overrides(String name, Class<?> base, int parameters) {
        return new ClassValue<>() {
            protected Boolean computeValue(Class<?> type) {
                for (var c=type; c!=null && c!=base; c=c.getSuperclass())
                    for (var m:c.getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount()==parameters) return true;
                return false;
            }
        };
    }

    public boolean clearContacts(ServerLevel level, Mob mob, Mailbox slot, AABB swept) {
        Plan p=slot.plan;
        if (p==null || CONTACT_ENTITY.get(mob.getClass()) || !contains(p.geometry.terrain.area,swept)
                || !p.geometry.terrain.current(level,mob)) return false;
        for (AABB contact:p.geometry.contacts) if (contact.intersects(swept)) return false;
        contactSkips++;
        return true;
    }

    private static Geometry geometry(Terrain t) {
        List<AABB> boxes = new ArrayList<>(), uncertain = new ArrayList<>(), contacts = new ArrayList<>();
        var owners = new it.unimi.dsi.fastutil.longs.LongArrayList();
        AABB a = t.area;
        for (int y=Mth.floor(a.minY-1e-7)-1; y<=Mth.floor(a.maxY+1e-7)+1; y++)
            for (int z=Mth.floor(a.minZ-1e-7)-1; z<=Mth.floor(a.maxZ+1e-7)+1; z++)
                for (int x=Mth.floor(a.minX-1e-7)-1; x<=Mth.floor(a.maxX+1e-7)+1; x++) {
                    BlockState state=t.state(x,y,z);
                    if (state.isAir()) continue;
                    if (!state.getFluidState().isEmpty() || CONTACT_BLOCK.get(state.getBlock().getClass()))
                        contacts.add(new AABB(x,y,z,x+1,y+1,z+1));
                    if (state.getBlock().getClass()==LiquidBlock.class && !t.water && !t.lava) continue;
                    if (!state.moonrise$hasCache() || DYNAMIC_SHAPE.get(state.getBlock().getClass())) {
                        // Dynamic/overhanging shapes may reach a neighboring block.
                        uncertain.add(new AABB(x-1,y-1,z-1,x+2,y+2,z+2));
                        continue;
                    }
                    VoxelShape shape=state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                    if (shape.isEmpty()) continue;
                    int before = boxes.size();
                    if (shape == Shapes.block()) boxes.add(new AABB(x,y,z,x+1,y+1,z+1));
                    else for (AABB part : shape.toAabbs()) boxes.add(part.move(x,y,z));
                    for (int i=before; i<boxes.size(); i++) owners.add(BlockPos.asLong(x,y,z));
                }
        return new Geometry(t,List.copyOf(boxes),List.copyOf(uncertain),List.copyOf(contacts),owners.toLongArray());
    }

    // null indicates an unresolved dynamic shape. Optional.empty is a verified absence of support.
    private static Optional<BlockPos> supportAt(Geometry g, AABB box) {
        AABB feet = new AABB(box.minX,box.minY-1e-6,box.minZ,box.maxX,box.minY,box.maxZ);
        if (!contains(g.terrain.area,feet)) return null;
        for (AABB unknown:g.uncertain) if (unknown.intersects(feet)) return null;
        Vec3 position = new Vec3((box.minX+box.maxX)*0.5,box.minY,(box.minZ+box.maxZ)*0.5);
        BlockPos best=null;
        double nearest=Double.POSITIVE_INFINITY;
        for (int i=0;i<g.boxes.size();i++) {
            if (!CollisionUtil.voxelShapeIntersect(feet,g.boxes.get(i))) continue;
            BlockPos pos=BlockPos.of(g.owners[i]);
            double dist=pos.distToCenterSqr(position);
            if (dist<nearest || dist==nearest && best.compareTo(pos)<0) { best=pos; nearest=dist; }
        }
        return Optional.ofNullable(best);
    }

    public Optional<BlockPos> support(ServerLevel level,Mob mob,Mailbox slot,AABB box) {
        Plan p=slot.plan;
        if (p==null || p.support==null || !box.equals(p.supportedBox) || !p.geometry.terrain.current(level,mob)) return null;
        supports++;
        return p.support;
    }

    private static boolean contains(AABB a, AABB b) {
        return b.minX>=a.minX && b.minY>=a.minY && b.minZ>=a.minZ && b.maxX<=a.maxX && b.maxY<=a.maxY && b.maxZ<=a.maxZ;
    }
    static Envelope envelope(Geometry g,AABB box) {
        double radius=0.6;
        AABB area=box.inflate(radius);
        if (!contains(g.terrain.area,area)) return null;
        for (AABB unknown : g.uncertain) if (unknown.intersects(area)) return null;
        double down=CollisionUtil.performCollisions(new Vec3(0,-radius,0),box,List.of(),g.boxes).y;
        double up=CollisionUtil.performCollisions(new Vec3(0,radius,0),box,List.of(),g.boxes).y;
        AABB reachable = new AABB(area.minX,box.minY+down,area.minZ,area.maxX,box.maxY+up,area.maxZ);
        for (AABB solid : g.boxes) if (solid.intersects(reachable)) return null;
        return new Envelope(down,up,radius);
    }

    static Vec3 clip(Geometry g,AABB box,Vec3 motion,boolean grounded,float step) {
        AABB swept=box.expandTowards(motion);
        for (AABB unknown : g.uncertain) if (unknown.intersects(swept)) return null;
        Vec3 clipped=CollisionUtil.performCollisions(motion,box,List.of(),g.boxes);
        boolean down=motion.y<0 && clipped.y!=motion.y;
        if (step<=0 || !grounded && !down || clipped.x==motion.x && clipped.z==motion.z) return clipped;
        AABB base=down ? box.move(0,clipped.y,0) : box;
        AABB raised=base.expandTowards(motion.x,step,motion.z);
        if (!down) raised=raised.expandTowards(0,-1e-5,0);
        if (!contains(g.terrain.area,raised)) return null;
        for (AABB unknown : g.uncertain) if (unknown.intersects(raised)) return null;
        var near=new ArrayList<AABB>();
        for (AABB solid : g.boxes) if (solid.intersects(raised.inflate(1e-7))) near.add(solid);
        for (float height : net.minecraft.world.entity.Entity.calculateStepHeights(base,List.of(),near,step,(float)clipped.y)) {
            Vec3 next=CollisionUtil.performCollisions(new Vec3(motion.x,height,motion.z),base,List.of(),near);
            if (next.horizontalDistanceSqr()>clipped.horizontalDistanceSqr()) return next.add(0,base.minY-box.minY,0);
        }
        return clipped;
    }

    public Vec3 resolve(ServerLevel level, Mob mob, Mailbox slot, AABB box, Vec3 motion, List<AABB> entities) {
        Plan p=slot.plan;
        if (p != null && entities.isEmpty() && !level.getWorldBorder().isInsideCloseToBorder(mob,box.expandTowards(motion))
                && contains(p.geometry.terrain.area,box.expandTowards(motion)) && p.geometry.terrain.current(level,mob)) {
            boolean sameBox=p.origin.equals(box);
            if (sameBox && p.input.equals(motion) && p.grounded==mob.onGround() && p.step==mob.maxUpStep() && p.clipped!=null) {
                exact++;
                return p.clipped;
            }
            if (sameBox && p.envelope!=null) {
                Vec3 result=p.envelope.resolve(motion);
                if (result!=null) { envelopeHits++; return result; }
            }
            Vec3 result=clip(p.geometry,box,motion,mob.onGround(),mob.maxUpStep());
            if (result!=null) { adjusted++; return result; }
        }
        fallback++;
        return null;
    }
}
