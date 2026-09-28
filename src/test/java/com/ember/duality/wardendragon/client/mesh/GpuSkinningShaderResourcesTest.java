package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

import org.junit.jupiter.api.Test;

/**
 * The namespace-fallback ResourceProvider is what lets a non-namespaced
 * shader name still load assets from the mod's own namespace; these tests pin
 * that mapping with a fake delegate, no client bootstrap needed.
 */
class GpuSkinningShaderResourcesTest {

    @Test
    void minecraftNamespaceMissesRetryInTheModNamespace() {
        ResourceLocation miss = new ResourceLocation("minecraft",
                "shaders/core/g1_skinning.json");
        ResourceLocation modAsset = ResourceLocation.fromNamespaceAndPath(
                WardenDragonG1ModelFactory.NAMESPACE, miss.getPath());
        Resource resource = resource();
        FakeResources delegate = new FakeResources(Map.of(modAsset, resource));

        Optional<Resource> resolved = new GpuSkinningShader.ModNamespaceResources(
                delegate).getResource(miss);

        assertTrue(resolved.isPresent());
        assertEquals(resource, resolved.get());
        assertEquals(List.of(miss, modAsset), delegate.queries);
    }

    @Test
    void minecraftNamespaceHitsReturnWithoutFallback() {
        ResourceLocation hit = new ResourceLocation("minecraft",
                "shaders/include/fog.glsl");
        Resource resource = resource();
        FakeResources delegate = new FakeResources(Map.of(hit, resource));

        Optional<Resource> resolved = new GpuSkinningShader.ModNamespaceResources(
                delegate).getResource(hit);

        assertTrue(resolved.isPresent());
        assertEquals(List.of(hit), delegate.queries);
    }

    @Test
    void otherNamespacesPassThroughUntouched() {
        ResourceLocation other = ResourceLocation.fromNamespaceAndPath(
                "somewhere_else", "shaders/core/thing.json");
        FakeResources delegate = new FakeResources(Map.of());

        Optional<Resource> resolved = new GpuSkinningShader.ModNamespaceResources(
                delegate).getResource(other);

        assertTrue(resolved.isEmpty());
        assertEquals(List.of(other), delegate.queries);
    }

    private static Resource resource() {
        return new Resource(null,
                () -> new ByteArrayInputStream(new byte[0]));
    }

    private static final class FakeResources implements ResourceProvider {
        private final Map<ResourceLocation, Resource> assets;
        private final List<ResourceLocation> queries = new ArrayList<>();

        private FakeResources(Map<ResourceLocation, Resource> assets) {
            this.assets = new LinkedHashMap<>(assets);
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation location) {
            queries.add(location);
            return Optional.ofNullable(assets.get(location));
        }
    }
}
