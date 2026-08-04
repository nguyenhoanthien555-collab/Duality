package com.ember.duality.element.projectile.loader;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.MovementType;
import com.ember.duality.element.projectile.ProjectileBuilder;
import com.ember.duality.element.projectile.ProjectileDefinition;
import com.ember.duality.element.projectile.ProjectileRegistry;
import com.ember.duality.element.projectile.client.ProjectileRenderType;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;

/**
 * Datapack reload listener loading projectile definitions from data/namespace/duality/projectiles.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ProjectileLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final ProjectileLoader INSTANCE = new ProjectileLoader();

    private ProjectileLoader() {
        super(GSON, "duality/projectiles");
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
        Duality.LOGGER.info("Registered ProjectileLoader datapack reload listener.");
    }

    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objectMap, @Nonnull ResourceManager resourceManager, @Nonnull ProfilerFiller profiler) {
        Duality.LOGGER.info("Loading datapack projectiles from data/*/duality/projectiles/...");
        Map<ResourceLocation, ProjectileDefinition> loaded = new HashMap<>();

        objectMap.forEach((fileId, json) -> {
            try {
                ProjectileJson dto = GSON.fromJson(json, ProjectileJson.class);
                if (!ProjectileValidator.validate(dto, fileId)) return;

                ResourceLocation id = new ResourceLocation(dto.id());
                MovementType movement = MovementType.NORMAL;
                if (dto.movementType() != null) {
                    try { movement = MovementType.valueOf(dto.movementType().toUpperCase()); } catch (Exception ignored) {}
                }

                ProjectileRenderType render = ProjectileRenderType.SPRITE;
                if (dto.renderType() != null) {
                    try { render = RENDER_TYPE_PLACEHOLDER(dto.renderType()); } catch (Exception ignored) {}
                }

                ProjectileBuilder builder = new ProjectileBuilder(id)
                        .displayName(dto.displayName() != null ? Component.literal(dto.displayName()) : Component.literal(id.getPath()))
                        .speed(dto.speed() != null ? dto.speed() : 1.5)
                        .gravity(dto.gravity() != null ? dto.gravity() : 0.03)
                        .drag(dto.drag() != null ? dto.drag() : 0.01)
                        .lifetime(dto.lifetime() != null ? dto.lifetime() : 100)
                        .hitboxSize(dto.hitboxSize() != null ? dto.hitboxSize() : 0.35f)
                        .pierce(dto.pierce() != null ? dto.pierce() : 0)
                        .ricochet(dto.ricochet() != null ? dto.ricochet() : 0)
                        .homingStrength(dto.homingStrength() != null ? dto.homingStrength() : 0.0)
                        .movementType(movement)
                        .renderType(render);

                if (dto.trailParticle() != null) builder.trailParticle(new ResourceLocation(dto.trailParticle()));
                if (dto.impactParticle() != null) builder.impactParticle(new ResourceLocation(dto.impactParticle()));
                if (dto.travelSound() != null) builder.travelSound(new ResourceLocation(dto.travelSound()));
                if (dto.impactSound() != null) builder.impactSound(new ResourceLocation(dto.impactSound()));

                if (dto.tags() != null) dto.tags().forEach(builder::addTag);

                ProjectileDefinition def = builder.build();
                loaded.put(id, def);
                Duality.LOGGER.debug("Loaded projectile definition: {}", id);
            } catch (Exception e) {
                Duality.LOGGER.error("Failed to parse projectile JSON file '{}': {}", fileId, e.getMessage(), e);
            }
        });

        ProjectileRegistry.reload(loaded);
        Duality.LOGGER.info("Successfully loaded {} projectile definitions from datapacks.", loaded.size());
    }

    private static ProjectileRenderType RENDER_TYPE_PLACEHOLDER(String val) {
        try {
            return ProjectileRenderType.valueOf(val.toUpperCase());
        } catch (Exception e) {
            return ProjectileRenderType.SPRITE;
        }
    }
}
