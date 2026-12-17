package de.erethon.papyrus.world;

import ca.spottedleaf.moonrise.patches.collisions.CollisionUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

@org.bukkit.support.environment.VanillaFeature
class MobMovementWorkersTest {
    private static final AABB AREA = new AABB(-5,-5,-5,5,5,5);
    private static final AABB BODY = new AABB(-0.3,0,-0.3,0.3,1.8,0.3);
    private static MobMovementWorkers.Geometry geometry(List<AABB> solids, List<AABB> dynamic) {
        return new MobMovementWorkers.Geometry(new MobMovementWorkers.Terrain(AREA,0,0,0,0,0,null,null,false,false),
                solids,dynamic,List.of(),new long[solids.size()]);
    }

    @Test void changingInputsMatchNativeForGroundAirAndCeiling() {
        Random random = new Random(1702);
        var ground = new AABB(-4,-1,-4,4,0,4);
        var ceiling = new AABB(-4,2.25,-4,4,3,4);
        for (var solids : List.of(List.<AABB>of(),List.of(ground),List.of(ceiling),List.of(ground,ceiling))) {
            var geometry = geometry(solids,List.of());
            var envelope = MobMovementWorkers.envelope(geometry,BODY);
            assertNotNull(envelope);
            for (int i=0;i<1000;i++) {
                var motion = new Vec3(random.nextDouble(-0.6,0.6),random.nextDouble(-0.6,0.6),random.nextDouble(-0.6,0.6));
                var nativeResult = CollisionUtil.performCollisions(motion,BODY,List.of(),solids);
                assertEquals(0.0,nativeResult.distanceTo(envelope.resolve(motion)),1e-10);
                assertEquals(0.0,nativeResult.distanceTo(MobMovementWorkers.clip(geometry,BODY,motion,false,0)),1e-10);
            }
        }
    }

    @Test void obstaclesStepsAndContextDependentContacts() {
        var wall = new AABB(0.5,0,-1,1.5,3,1);
        var step = new AABB(0.5,0,-1,1.5,0.5,1);
        var motion = new Vec3(0.55,0,0);
        var solid = geometry(List.of(wall),List.of());
        assertNull(MobMovementWorkers.envelope(solid,BODY));
        assertEquals(0.2,MobMovementWorkers.clip(solid,BODY,motion,false,0).x,1e-9);
        var stepped = MobMovementWorkers.clip(geometry(List.of(step),List.of()),BODY,motion,true,0.6f);
        assertEquals(motion.x,stepped.x,1e-9);
        assertEquals(0.5,stepped.y,1e-9);
        var uncertain = geometry(List.of(),List.of(wall));
        assertNull(MobMovementWorkers.clip(uncertain,BODY,motion,false,0));
        assertEquals(new Vec3(-1,2,0),MobMovementWorkers.clip(uncertain,BODY,new Vec3(-1,2,0),false,0));
    }
}
