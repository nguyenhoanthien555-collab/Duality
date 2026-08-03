package com.ember.duality.curios;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.InterModComms;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import top.theillusivec4.curios.api.SlotTypeMessage;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CuriosSetup {

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE,
                () -> new SlotTypeMessage.Builder("duality_artifact")
                        .icon(new ResourceLocation("curios", "slot/empty_curio_slot"))
                        .priority(200).size(3).build());
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE,
                () -> new SlotTypeMessage.Builder("duality_relic")
                        .icon(new ResourceLocation("curios", "slot/empty_curio_slot"))
                        .priority(220).size(5).build());
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE,
                () -> new SlotTypeMessage.Builder("duality_book")
                        .icon(new ResourceLocation("curios", "slot/empty_curio_slot"))
                        .priority(180).size(3).build());
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE,
                () -> new SlotTypeMessage.Builder("duality_necklace")
                        .icon(new ResourceLocation("curios", "slot/empty_necklace_slot"))
                        .priority(160).size(4).build());
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE,
                () -> new SlotTypeMessage.Builder("duality_ring")
                        .icon(new ResourceLocation("curios", "slot/empty_ring_slot"))
                        .priority(150).size(4).build());
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE,
                () -> new SlotTypeMessage.Builder("duality_charm")
                        .icon(new ResourceLocation("curios", "slot/empty_charm_slot"))
                        .priority(140).size(3).build());
    }
}

