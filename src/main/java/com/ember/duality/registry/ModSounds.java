package com.ember.duality.registry;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {

    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Duality.MOD_ID);

    public static final RegistryObject<SoundEvent> STATE_SWITCH = register("state_switch");
    public static final RegistryObject<SoundEvent> BALANCE_BREAK = register("balance_break");
    public static final RegistryObject<SoundEvent> EQUINOX_SLASH = register("equinox_slash");
    public static final RegistryObject<SoundEvent> OVERLOAD_PULSE = register("overload_pulse");
    public static final RegistryObject<SoundEvent> PERFECT_BALANCE_AMBIENT = register("perfect_balance_ambient");
    public static final RegistryObject<SoundEvent> RELIC_WHISPER = register("relic_whisper");

    // Voice sounds — replace .ogg files with real voice acting
    public static final RegistryObject<SoundEvent> RELIC_VOICE_FIRST = register("relic_voice_first");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_CURIOUS = register("relic_voice_curious");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_ANCIENT = register("relic_voice_ancient");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_WARM = register("relic_voice_warm");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_DARK = register("relic_voice_dark");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_LIGHT = register("relic_voice_light");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_BREAK = register("relic_voice_break");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_DEATH = register("relic_voice_death");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_VICTORY = register("relic_voice_victory");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_OVERLOAD = register("relic_voice_overload");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Duality.MOD_ID, name)));
    }

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
