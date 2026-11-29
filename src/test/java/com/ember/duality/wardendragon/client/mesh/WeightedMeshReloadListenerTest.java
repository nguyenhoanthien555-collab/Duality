package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import org.junit.jupiter.api.Test;

class WeightedMeshReloadListenerTest {
    private static final Path ROOT =
            Path.of("src/main/resources/assets/duality_warden_dragon");
    private static final Path MESH = ROOT.resolve(
            "weighted_mesh/entity/warden_dragon.weighted_mesh.json");
    private static final Path GEO = ROOT.resolve(
            "geo/entity/warden_dragon.geo.json");
    private static final Path ATLAS = ROOT.resolve(
            "textures/entity/warden_dragon.png");

    @Test
    void atomicallyReplacesValidatedGenerations() throws IOException {
        WeightedMeshReloadListener listener =
                WeightedMeshReloadListener.createForTest();
        assertThrows(IllegalStateException.class, listener::snapshot);

        reload(listener, resources(Files.readAllBytes(MESH),
                Files.readAllBytes(GEO), Files.readAllBytes(ATLAS)));
        WeightedMeshSnapshot first = listener.snapshot();
        assertEquals(1, first.generation());

        reload(listener, resources(Files.readAllBytes(MESH),
                Files.readAllBytes(GEO), Files.readAllBytes(ATLAS)));
        WeightedMeshSnapshot second = listener.snapshot();
        assertEquals(2, second.generation());
        assertNotSame(first, second);
    }

    @Test
    void failedReloadClearsPreviouslyPublishedSnapshot() throws IOException {
        WeightedMeshReloadListener listener =
                WeightedMeshReloadListener.createForTest();
        reload(listener, resources(Files.readAllBytes(MESH),
                Files.readAllBytes(GEO), Files.readAllBytes(ATLAS)));

        byte[] tamperedGeo = Files.readAllBytes(GEO);
        tamperedGeo[0] ^= 1;
        assertThrows(CompletionException.class,
                () -> reload(listener, resources(Files.readAllBytes(MESH),
                        tamperedGeo, Files.readAllBytes(ATLAS))));
        assertThrows(IllegalStateException.class, listener::snapshot);
    }

    @Test
    void profilingDoesNotChangeAtomicPublication() throws IOException {
        AtomicLong clock = new AtomicLong();
        WeightedMeshReloadListener listener =
                WeightedMeshReloadListener.createForTest(
                        () -> clock.addAndGet(10), true);

        reload(listener, resources(Files.readAllBytes(MESH),
                Files.readAllBytes(GEO), Files.readAllBytes(ATLAS)));

        assertEquals(1, listener.snapshot().generation());
    }

    @Test
    void missingResourceFailsWithoutPublishing() throws IOException {
        WeightedMeshReloadListener listener =
                WeightedMeshReloadListener.createForTest();
        ResourceManager manager = resources(Files.readAllBytes(MESH),
                Files.readAllBytes(GEO), null);

        assertThrows(CompletionException.class,
                () -> reload(listener, manager));
        assertThrows(IllegalStateException.class, listener::snapshot);
    }

    private static void reload(WeightedMeshReloadListener listener,
            ResourceManager manager) {
        net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier
                barrier = new net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier() {
                    @Override
                    public <T> java.util.concurrent.CompletableFuture<T> wait(T value) {
                        return java.util.concurrent.CompletableFuture.completedFuture(value);
                    }
                };
        listener.reload(barrier,
                manager, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE,
                Runnable::run, Runnable::run).join();
    }

    private static ResourceManager resources(byte[] mesh, byte[] geo, byte[] atlas) {
        Map<ResourceLocation, byte[]> bytes = new java.util.HashMap<>();
        if (mesh != null) bytes.put(WeightedMeshReloadListener.MESH, mesh.clone());
        if (geo != null) bytes.put(WeightedMeshReloadListener.GEO, geo.clone());
        if (atlas != null) bytes.put(WeightedMeshReloadListener.ATLAS, atlas.clone());
        return new ByteResourceManager(bytes);
    }

    private static final class ByteResourceManager implements ResourceManager {
        private final Map<ResourceLocation, byte[]> bytes;

        private ByteResourceManager(Map<ResourceLocation, byte[]> bytes) {
            this.bytes = Map.copyOf(bytes);
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation location) {
            List<Resource> stack = getResourceStack(location);
            return stack.isEmpty() ? Optional.empty()
                    : Optional.of(stack.get(stack.size() - 1));
        }

        @Override
        public Set<String> getNamespaces() {
            return Set.of(WardenDragonG1ModelFactory.NAMESPACE);
        }

        @Override
        public List<Resource> getResourceStack(ResourceLocation location) {
            byte[] content = bytes.get(location);
            if (content == null) return List.of();
            return List.of(new Resource(new TestPackResources(),
                    () -> new ByteArrayInputStream(content)));
        }

        @Override
        public Map<ResourceLocation, Resource> listResources(String path,
                java.util.function.Predicate<ResourceLocation> filter) {
            return Map.of();
        }

        @Override
        public Map<ResourceLocation, List<Resource>> listResourceStacks(String path,
                java.util.function.Predicate<ResourceLocation> filter) {
            return Map.of();
        }

        @Override
        public Stream<PackResources> listPacks() {
            return Stream.empty();
        }
    }

    private static final class TestPackResources implements PackResources {
        @Override public net.minecraft.server.packs.resources.IoSupplier<InputStream>
                getRootResource(String... path) { return null; }
        @Override public net.minecraft.server.packs.resources.IoSupplier<InputStream>
                getResource(net.minecraft.server.packs.PackType type,
                        ResourceLocation location) { return null; }
        @Override public void listResources(net.minecraft.server.packs.PackType type,
                String namespace, String path, ResourceOutput output) {}
        @Override public Set<String> getNamespaces(
                net.minecraft.server.packs.PackType type) { return Set.of(); }
        @Override public <T> T getMetadataSection(
                net.minecraft.server.packs.metadata.MetadataSectionSerializer<T> serializer)
                throws IOException { return null; }
        @Override public String packId() { return "weighted-mesh-test"; }
        @Override public void close() {}
    }
}
