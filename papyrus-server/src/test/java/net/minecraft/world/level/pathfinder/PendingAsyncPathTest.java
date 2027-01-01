package net.minecraft.world.level.pathfinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.support.environment.VanillaFeature;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * PathNavigation.getPath() hands out a path that is still being searched. Vanilla code only checks isDone() before it reads nodes,
 * so no public method of Path may throw on it. A method that a later version adds to Path is covered without a change here.
 */
@VanillaFeature
public class PendingAsyncPathTest {
    private static final BlockPos TARGET = new BlockPos(7, 64, -3);

    @Test
    void noPublicMethodThrowsWhilePending() throws ReflectiveOperationException {
        AsyncPath pending = path(new CompletableFuture<>());
        assertFalse(pending.isProcessed());
        callEverything(pending);
        assertFalse(pending.isDone(), "A pending path counts as in progress");
        assertTrue(pending.canReach());
        assertEquals(TARGET, pending.getNextNodePos());
    }

    @Test
    void noPublicMethodThrowsAfterAFailedSearch() throws ReflectiveOperationException {
        CompletableFuture<Path> failed = new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("search failed"));
        AsyncPath path = path(failed);
        assertTrue(path.isProcessed());
        assertNull(path.getProcessedPath());
        callEverything(path);
        assertFalse(path.canReach());
    }

    private static AsyncPath path(final CompletableFuture<Path> future) {
        return new AsyncPath(Set.of(TARGET), 1, null, Vec3.ZERO, future, () -> {});
    }

    /** Twice, so that every method also runs after advance() and setNextNodeIndex(). */
    private static void callEverything(final Path path) throws ReflectiveOperationException {
        Entity entity = mock(Entity.class);
        for (int round = 0; round < 2; round++) {
            for (Method method : Path.class.getDeclaredMethods()) {
                if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers()) || method.isSynthetic()) {
                    continue;
                }
                Object[] arguments = new Object[method.getParameterCount()];
                for (int i = 0; i < arguments.length; i++) {
                    Class<?> type = method.getParameterTypes()[i];
                    arguments[i] = type == int.class ? (Object) 0
                        : type == Entity.class ? entity
                        : type == Node.class ? new Node(0, 0, 0)
                        : type == Path.class || type == Object.class ? path
                        : null;
                }
                try {
                    method.invoke(path, arguments);
                } catch (InvocationTargetException thrown) {
                    fail(method + " threw on " + path, thrown.getCause());
                }
            }
        }
    }
}
