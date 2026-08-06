package com.ember.duality.curios;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.InterModComms;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotTypeMessage;

import javax.annotation.Nullable;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CuriosSetup {

    /** Curios slot identifier holding the two active Element Charms. */
    public static final String ELEMENT_CHARM_SLOT = "duality_element_charm";

    /** Number of active Element Charm slots: slot 0 casts on G, slot 1 on H. */
    public static final int ELEMENT_CHARM_SLOT_COUNT = 2;

    private CuriosSetup() {}

    /**
     * Returns the Element Charm equipped in the given slot, or {@link ItemStack#EMPTY} when the slot
     * is empty, out of range, or Curios has no inventory for this entity.
     */
    public static ItemStack getCharmInSlot(@Nullable LivingEntity entity, int index) {
        if (entity == null || index < 0 || index >= ELEMENT_CHARM_SLOT_COUNT) {
            return ItemStack.EMPTY;
        }
        return CuriosApi.getCuriosInventory(entity)
                .map(inv -> inv.getStacksHandler(ELEMENT_CHARM_SLOT)
                        .filter(handler -> index < handler.getSlots())
                        .map(handler -> handler.getStacks().getStackInSlot(index))
                        .orElse(ItemStack.EMPTY))
                .orElse(ItemStack.EMPTY);
    }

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
        // Sprint 3.0: two active Element Charm slots. Slot 0 casts on G, slot 1 on H.
        // Separate from "duality_charm", which holds passive artifacts and is size 3.
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE,
                () -> new SlotTypeMessage.Builder(ELEMENT_CHARM_SLOT)
                        .icon(new ResourceLocation("curios", "slot/empty_charm_slot"))
                        .priority(130).size(2).build());
    }
}

