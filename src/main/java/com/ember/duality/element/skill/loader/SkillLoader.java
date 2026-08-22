package com.ember.duality.element.skill.loader;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillBuilder;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.effect.*;
import com.ember.duality.element.skill.field.SkillField;
import com.ember.duality.element.skill.target.TargetMode;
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
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Datapack reload listener parsing JSON files under `data/<namespace>/duality/skills/`.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SkillLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final SkillLoader INSTANCE = new SkillLoader();

    private SkillLoader() {
        super(GSON, "duality/skills");
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
        Duality.LOGGER.info("Registered SkillLoader datapack reload listener.");
    }

    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objectMap, @Nonnull ResourceManager resourceManager, @Nonnull ProfilerFiller profiler) {
        Duality.LOGGER.info("Loading datapack elemental skills from data/*/duality/skills/...");
        Map<ResourceLocation, ElementSkill> loadedSkills = new HashMap<>();

        objectMap.forEach((fileId, json) -> {
            try {
                SkillJson dto = GSON.fromJson(json, SkillJson.class);
                if (!SkillValidator.validate(dto, fileId)) return;

                ResourceLocation id = new ResourceLocation(dto.id());
                ResourceLocation elemId = new ResourceLocation(dto.elementId());

                TargetMode targetMode = TargetMode.SINGLE;
                if (dto.target() != null) {
                    try {
                        targetMode = TargetMode.valueOf(dto.target().toUpperCase(java.util.Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        // SkillValidator does not cover 'target', and parseEffect below already logs an
                        // unknown effect type — so this was the one authoring mistake in the file that
                        // went unreported. A skill written as "aoe" instead of "AREA" loaded as SINGLE:
                        // it cast, it damaged, and it hit one entity instead of a radius, which reads as
                        // a balance problem rather than a typo. Locale.ROOT because a Turkish-locale
                        // server upper-cases "line" to "LİNE" and would reject a valid definition.
                        Duality.LOGGER.warn("Skill '{}': unknown target '{}', using {} instead. "
                                        + "Valid values: {}",
                                id, dto.target(), targetMode,
                                java.util.Arrays.toString(TargetMode.values()));
                    }
                }

                ElementSkillBuilder builder = new ElementSkillBuilder(id)
                        .elementId(elemId)
                        .displayName(dto.displayName() != null ? Component.literal(dto.displayName()) : Component.literal(id.getPath()))
                        .description(dto.description() != null ? Component.literal(dto.description()) : Component.literal("Elemental skill"))
                        .cooldownTicks(dto.cooldownTicks() != null ? dto.cooldownTicks() : 0)
                        .castTimeTicks(dto.castTimeTicks() != null ? dto.castTimeTicks() : 0)
                        .manaCost(dto.manaCost() != null ? dto.manaCost() : 0.0)
                        .staminaCost(dto.staminaCost() != null ? dto.staminaCost() : 0.0)
                        .range(dto.range() != null ? dto.range() : 10.0)
                        .radius(dto.radius() != null ? dto.radius() : 0.0)
                        .baseDamage(dto.baseDamage() != null ? dto.baseDamage() : 0.0)
                        .projectile(dto.isProjectile() != null && dto.isProjectile())
                        .instant(dto.isInstant() == null || dto.isInstant())
                        .friendlyFire(dto.friendlyFire() != null && dto.friendlyFire())
                        .interruptible(dto.interruptible() == null || dto.interruptible())
                        .targetMode(targetMode);

                if (dto.animationId() != null) builder.animationId(new ResourceLocation(dto.animationId()));
                if (dto.soundId() != null) builder.soundId(new ResourceLocation(dto.soundId()));
                if (dto.particleId() != null) builder.particleId(new ResourceLocation(dto.particleId()));

                if (dto.tags() != null) {
                    dto.tags().forEach(builder::addTag);
                }

                // Parse Effect Pipeline Array
                if (dto.effects() != null && !dto.effects().isEmpty()) {
                    for (EffectJson ej : dto.effects()) {
                        SkillEffect effect = parseEffect(ej, elemId, dto.baseDamage());
                        if (effect != null) {
                            builder.addEffect(effect);
                        }
                    }
                } else {
                    // Fallback default effects if none explicitly specified
                    if (dto.baseDamage() != null && dto.baseDamage() > 0.0) {
                        builder.addEffect(new DamageEffect(dto.baseDamage()));
                    }
                    builder.addEffect(new ApplyElementEffect(elemId, 200, 1));
                }

                builder.field(parseField(dto.field(), elemId, dto.baseDamage()));

                ElementSkill skill = builder.build();
                loadedSkills.put(id, skill);
                Duality.LOGGER.debug("Loaded skill definition: {} [{}]", id, elemId);
            } catch (Exception e) {
                Duality.LOGGER.error("Failed to parse skill JSON file '{}': {}", fileId, e.getMessage(), e);
            }
        });

        ElementSkillRegistry.reload(loadedSkills);
        Duality.LOGGER.info("Successfully loaded {} elemental skills from datapacks.", loadedSkills.size());
    }

    private SkillEffect parseEffect(EffectJson ej, ResourceLocation defaultElem, Double defaultDmg) {
        if (ej == null || ej.type() == null) return null;
        try {
            // Locale.ROOT: the default locale upper-cases "spawn_projectile" to "SPAWN_PROJECTİLE" on a
            // Turkish-locale server, which matches neither the keyword nor any enum constant.
            String tStr = ej.type().toUpperCase(java.util.Locale.ROOT);
            if (tStr.equals("SPAWN_PROJECTILE")) {
                return new SpawnProjectileEffect(new ResourceLocation(projectileId(ej)));
            }
            SkillEffectType type = SkillEffectType.valueOf(tStr);
            return switch (type) {
                case DAMAGE -> new DamageEffect(ej.value() != null ? ej.value() : (defaultDmg != null ? defaultDmg : 0.0));
                case APPLY_ELEMENT -> new ApplyElementEffect(
                        ej.element() != null ? new ResourceLocation(ej.element()) : defaultElem,
                        ej.duration() != null ? ej.duration() : 200,
                        ej.intensity() != null ? ej.intensity() : 1
                );
                case HEAL -> new HealEffect(ej.value() != null ? ej.value().floatValue() : 5.0f);
                case KNOCKBACK -> new KnockbackEffect(ej.value() != null ? ej.value() : 0.5);
                case PARTICLE -> new ParticleEffect(
                        ej.particle() != null ? new ResourceLocation(ej.particle()) : new ResourceLocation("minecraft:flame"),
                        ej.count() != null ? ej.count() : 10
                );
                case SOUND -> new SoundEffect(
                        ej.sound() != null ? new ResourceLocation(ej.sound()) : new ResourceLocation("minecraft:entity.generic.explode"),
                        ej.volume() != null ? ej.volume() : 1.0f,
                        ej.pitch() != null ? ej.pitch() : 1.0f
                );
                case STATUS -> new StatusEffect(
                        ej.status() != null ? new ResourceLocation(ej.status()) : new ResourceLocation("minecraft:slowness"),
                        ej.duration() != null ? ej.duration() : 100,
                        ej.intensity() != null ? ej.intensity() : 0
                );
                // SPAWN_ENTITY is the type SpawnProjectileEffect itself reports, but the only spelling
                // the parser accepted was the "SPAWN_PROJECTILE" keyword above — so an author who read
                // SkillEffectType and wrote the constant's own name got a skill that cast and launched
                // nothing. Both spellings build the same effect now.
                case SPAWN_ENTITY -> new SpawnProjectileEffect(new ResourceLocation(projectileId(ej)));
                // CUSTOM is the one constant with no effect class behind it. It parsed cleanly and then
                // vanished, because the caller skips a null effect — a skill whose whole payload was
                // CUSTOM registered as a cast that fires and does nothing. Reported rather than dropped
                // from the enum, since the constant is part of the datapack-facing vocabulary. Listing
                // both cases explicitly also retires the `default` branch, so a tenth constant is a
                // compile error here instead of a silent skip.
                case CUSTOM -> {
                    Duality.LOGGER.warn("Skill effect type CUSTOM has no implementation; "
                            + "the effect was skipped");
                    yield null;
                }
            };
        } catch (Exception e) {
            Duality.LOGGER.error("Error parsing effect json: {}", e.getMessage());
            return null;
        }
    }

    /**
     * The projectile a spawn effect launches: the {@code element} field, else {@code particle}, else the
     * fireball. Shared so the {@code SPAWN_PROJECTILE} keyword and the {@code SPAWN_ENTITY} constant
     * cannot drift apart in what they read.
     */
    private static String projectileId(EffectJson ej) {
        if (ej.element() != null) return ej.element();
        return ej.particle() != null ? ej.particle() : "duality:fireball";
    }

    /**
     * Builds the optional lingering field a skill declared, or null when it declared none.
     *
     * <p>Its pulse effects go through the same {@link #parseEffect} the release effects do, so the
     * field's damage, elemental application and statuses are the same objects the pipeline already
     * knows — no field-specific effect type exists, and none is needed. A block that parses to no
     * usable effect returns null rather than an empty field, so a typo produces an ordinary
     * single-instant skill instead of an invisible no-op ticking on the server every interval.
     */
    @Nullable
    private SkillField parseField(@Nullable FieldJson fj, ResourceLocation defaultElem, Double defaultDmg) {
        if (fj == null || fj.effects() == null || fj.effects().isEmpty()) return null;

        List<SkillEffect> pulse = new ArrayList<>();
        for (EffectJson ej : fj.effects()) {
            SkillEffect effect = parseEffect(ej, defaultElem, defaultDmg);
            if (effect != null) pulse.add(effect);
        }
        if (pulse.isEmpty()) return null;

        return new SkillField(
                fj.durationTicks() != null ? fj.durationTicks() : 100,
                fj.intervalTicks() != null ? fj.intervalTicks() : 20,
                fj.radius() != null ? fj.radius() : 5.0,
                new SkillEffectPipeline(pulse)
        );
    }
}
