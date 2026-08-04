package com.ember.duality.element.projectile.loader;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * DTO for deserializing projectile definitions from JSON datapack files under data/namespace/duality/projectiles.
 */
public record ProjectileJson(
        String id,
        @SerializedName("display_name") String displayName,
        Double speed,
        Double gravity,
        Double drag,
        Integer lifetime,
        @SerializedName("hitboxSize") Float hitboxSize,
        Integer pierce,
        Integer ricochet,
        @SerializedName("homingStrength") Double homingStrength,
        @SerializedName("movementType") String movementType,
        @SerializedName("trailParticle") String trailParticle,
        @SerializedName("impactParticle") String impactParticle,
        @SerializedName("travelSound") String travelSound,
        @SerializedName("impactSound") String impactSound,
        @SerializedName("renderType") String renderType,
        List<String> tags
) {}
