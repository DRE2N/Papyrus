package de.erethon.papyrus.world;

import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.reflect.AccessFlag;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.bukkit.support.RegistryHelper;
import org.bukkit.support.environment.VanillaFeature;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * An ImposterProtoChunk has no sections of its own, it uses the array of the finished chunk it wraps. Every method that works on that
 * array directly would read or change a live chunk, possibly from a worldgen thread. So the imposter has to override all of them.
 * <p>
 * If this fails after an update of Paper, look at the new method: override it in ImposterProtoChunk so that it passes the call on to the
 * wrapped chunk (reads) or does nothing (writes). Only add it to ALLOWED if it is safe on a live chunk from any thread.
 */
@VanillaFeature
class ImposterSectionsTest {

    /** Methods that may use the array without an override, with the reason. */
    private static final Map<String, String> ALLOWED = Map.of(
        "net/minecraft/world/level/chunk/ChunkAccess.<init>", "Stores the array of the wrapped chunk and leaves it alone, see usesTheSectionsOfItsChunk"
    );
    private static final String SECTIONS = LevelChunkSection[].class.descriptorString(); // the type, so that a renamed field is still found

    @Test
    void overridesEveryMethodThatUsesTheSections() throws IOException {
        Set<String> imposterMethods = new HashSet<>();
        for (MethodModel method : read(ImposterProtoChunk.class).methods()) {
            imposterMethods.add(signature(method));
        }

        Set<String> users = new TreeSet<>(), missing = new TreeSet<>();
        for (Class<?> type = ImposterProtoChunk.class.getSuperclass(); type != Object.class; type = type.getSuperclass()) {
            String owner = type.getName().replace('.', '/');
            for (MethodModel method : read(type).methods()) {
                if (!usesSections(method)) {
                    continue;
                }
                users.add(signature(method));
                // Nothing overrides a private, static or final method, for example the body of a lambda
                boolean overridden = imposterMethods.contains(signature(method))
                    && !method.flags().has(AccessFlag.PRIVATE) && !method.flags().has(AccessFlag.STATIC) && !method.flags().has(AccessFlag.FINAL);
                if (!overridden && !ALLOWED.containsKey(owner + "." + method.methodName().stringValue())) {
                    missing.add(owner + "." + signature(method));
                }
            }
        }
        assertEquals(Set.of(), missing, "These methods use the sections directly and would work on a live chunk through an ImposterProtoChunk");
        assertTrue(users.stream().anyMatch(user -> user.startsWith("getSections(")), "The search finds nothing any more, it has to be adapted: " + users);

        // The overrides must not lead back to the array either
        for (MethodModel method : read(ImposterProtoChunk.class).methods()) {
            assertFalse(usesSections(method), () -> signature(method) + " in ImposterProtoChunk uses the sections directly");
            if (method.methodName().equalsString("<init>")) {
                continue;
            }
            method.code().ifPresent(code -> code.forEach(element -> {
                if (element instanceof InvokeInstruction call && call.opcode() == java.lang.classfile.Opcode.INVOKESPECIAL) {
                    assertFalse(users.contains(call.name().stringValue() + call.type().stringValue()), () -> signature(method) + " in ImposterProtoChunk calls super." + call.name().stringValue());
                }
            }));
        }
    }

    @Test
    void noOtherClassUsesTheSectionsOfAnImposter() throws Exception {
        Set<String> chunkTypes = new HashSet<>();
        for (Class<?> type = ImposterProtoChunk.class; type != Object.class; type = type.getSuperclass()) {
            chunkTypes.add(type.getName().replace('.', '/'));
        }
        URI location = ChunkAccess.class.getProtectionDomain().getCodeSource().getLocation().toURI();
        Path source = Path.of(location);
        if (Files.isDirectory(source)) {
            assertNoOtherUser(source, chunkTypes);
        } else {
            try (FileSystem jar = FileSystems.newFileSystem(source)) {
                assertNoOtherUser(jar.getPath("/"), chunkTypes);
            }
        }
    }

    private static void assertNoOtherUser(Path root, Set<String> chunkTypes) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(file -> file.toString().endsWith(".class")).toList();
        }
        List<String> users = files.parallelStream().flatMap(file -> {
            ClassModel model = read(file);
            if (chunkTypes.contains(model.thisClass().asInternalName())) {
                return Stream.empty();
            }
            List<String> found = new ArrayList<>();
            model.constantPool().forEach(entry -> {
                if (entry instanceof FieldRefEntry field && field.type().equalsString(SECTIONS) && chunkTypes.contains(field.owner().asInternalName())) {
                    found.add(model.thisClass().asInternalName());
                }
            });
            return found.stream();
        }).sorted().toList();
        assertTrue(files.size() > 1000, "Only " + files.size() + " classes in " + root);
        assertEquals(List.of(), users, "These classes use the sections of a ChunkAccess directly, which may be an ImposterProtoChunk. They have to call getSections()");
    }

    @Test
    void usesTheSectionsOfItsChunk() throws ReflectiveOperationException {
        LevelChunk chunk = finishedChunk();
        LevelChunkSection[] sections = chunk.getSections();
        LevelChunkSection[] before = sections.clone();
        ImposterProtoChunk imposter = new ImposterProtoChunk(chunk);

        Field field = ChunkAccess.class.getDeclaredField("sections");
        field.setAccessible(true);
        assertSame(sections, field.get(imposter), "The imposter has sections of its own again");
        assertSame(sections, imposter.getSections());
        for (int i = 0; i < before.length; i++) {
            assertSame(before[i], sections[i], "The constructor changed section " + i + " of the wrapped chunk");
        }
    }

    @Test
    void biomeScanReportsOnlyTheDefaultBiome() throws ReflectiveOperationException {
        ImposterProtoChunk imposter = new ImposterProtoChunk(finishedChunk());
        Set<Holder<Biome>> biomes = new HashSet<>();
        imposter.collectBiomesInPalette(biomes);
        // As in vanilla. Otherwise terrain next to finished chunks changes, and workers read palettes that the main thread changes.
        assertEquals(Set.of(biome(Biomes.PLAINS)), biomes);
    }

    @Test
    void biomeWritesDoNotReachTheChunk() throws ReflectiveOperationException {
        LevelChunk chunk = finishedChunk();
        new ImposterProtoChunk(chunk).setBiome(0, 0, 0, biome(Biomes.DESERT));
        for (LevelChunkSection section : chunk.getSections()) {
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                assertEquals(biome(Biomes.MANGROVE_SWAMP), section.getBiome(x, y, z), "A write through the imposter changed the finished chunk");
            }
        }
        verify(chunk, never()).setBiome(anyInt(), anyInt(), anyInt(), any());
    }

    /** A finished chunk with Erethon's height that is a mangrove swamp everywhere. */
    private static LevelChunk finishedChunk() throws ReflectiveOperationException {
        PalettedContainerFactory factory = PalettedContainerFactory.create(RegistryHelper.registryAccess());
        LevelHeightAccessor height = LevelHeightAccessor.create(-64, 1088);
        ChunkPos pos = new ChunkPos(3, -7);
        LevelChunkSection[] sections = new LevelChunkSection[height.getSectionsCount()];
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new LevelChunkSection(factory, null, pos, height.getSectionYFromSectionIndex(i));
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                sections[i].setBiome(x, y, z, biome(Biomes.MANGROVE_SWAMP));
            }
        }
        ServerLevel level = mock(ServerLevel.class);
        when(level.palettedContainerFactory()).thenReturn(factory);
        LevelChunk chunk = mock(LevelChunk.class);
        Field heightField = ChunkAccess.class.getDeclaredField("levelHeightAccessor");
        heightField.setAccessible(true);
        heightField.set(chunk, height);
        when(chunk.getPos()).thenReturn(pos);
        when(chunk.getLevel()).thenReturn(level);
        when(chunk.getSections()).thenReturn(sections);
        return chunk;
    }

    private static Holder<Biome> biome(net.minecraft.resources.ResourceKey<Biome> key) {
        return RegistryHelper.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(key);
    }

    private static boolean usesSections(MethodModel method) {
        return method.code().stream().flatMap(code -> code.elementStream()).anyMatch(element -> element instanceof FieldInstruction field && field.type().equalsString(SECTIONS));
    }

    private static String signature(MethodModel method) {
        return method.methodName().stringValue() + method.methodType().stringValue();
    }

    private static ClassModel read(Class<?> type) throws IOException {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            return ClassFile.of().parse(in.readAllBytes());
        }
    }

    private static ClassModel read(Path file) {
        try {
            return ClassFile.of().parse(Files.readAllBytes(file));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
