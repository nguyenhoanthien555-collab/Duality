package com.ember.duality.data;

import com.ember.duality.Duality;
import net.minecraft.data.PackOutput;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.common.data.SoundDefinition;
import net.minecraftforge.common.data.SoundDefinitionsProvider;

public class ModSoundProvider extends SoundDefinitionsProvider {

    public ModSoundProvider(PackOutput output, ExistingFileHelper helper) {
        super(output, Duality.MOD_ID, helper);
    }

    @Override
    public void registerSounds() {
        add("state_switch", SoundDefinition.definition()
                .with(SoundDefinition.Sound.sound(new net.minecraft.resources.ResourceLocation("minecraft", "block/amethyst_block/chime"), SoundDefinition.SoundType.SOUND)
                        .volume(0.6).pitch(1.5))
                .with(SoundDefinition.Sound.sound(new net.minecraft.resources.ResourceLocation("minecraft", "block/amethyst_block/chime"), SoundDefinition.SoundType.SOUND)
                        .volume(0.6).pitch(0.5)));
    }
}
