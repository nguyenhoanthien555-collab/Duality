package com.ember.duality.data;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModItems;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.client.model.generators.ItemModelBuilder;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItemModelProvider extends ItemModelProvider {

    public ModItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, Duality.MOD_ID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        basicItem(ModItems.THE_CALL_OF_GOD.get());
        basicItem(ModItems.ECLIPSE_BLADE.get());
        basicItem(ModItems.ECLIPSE_SMITHING_TEMPLATE.get());
        basicItem(ModItems.LIGHT_PIECE.get());
        basicItem(ModItems.DARK_PIECE.get());
        basicItem(ModItems.GREATER_ESSENCE.get());
        // The trident presentation authority (Phase 2.9): ONE shared base model, rooted at
        // builtin/entity, owns the display transforms for every Aspect — the single source that fixes
        // the first-person pose and the GUI slot fit in one place instead of nine. The held weapon,
        // the ground item and the GUI slot all render the real GeckoLib mesh through the
        // GeoItemRenderer the item registers client-side; the 16x16 per-Aspect icons stay on disk
        // under textures/item/, but nothing reads them while the mesh owns every display context.
        ItemModelBuilder base = getBuilder("primordial_trident")
                .parent(new ModelFile.UncheckedModelFile("builtin/entity"));
        base.transforms()
                .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                    .rotation(0, 0, 0).translation(0, 4, -1).scale(0.72F).end()
                .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                    .rotation(0, 0, 0).translation(0, 4, -1).scale(0.72F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                    .rotation(30, 0, 0).translation(0.5F, 0.2F, -1.6F).scale(0.32F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                    .rotation(30, 0, 0).translation(0.5F, 0.2F, -1.6F).scale(0.32F).end()
                .transform(ItemDisplayContext.GUI)
                    .rotation(0, 0, -45).translation(-5, -5, 0).scale(0.5F).end()
                .transform(ItemDisplayContext.GROUND)
                    .rotation(0, 0, 0).translation(0, 3, 0).scale(0.34F).end()
                .transform(ItemDisplayContext.FIXED)
                    .rotation(0, 0, 0).translation(0, 0, 0).scale(0.56F).end()
                .transform(ItemDisplayContext.HEAD)
                    .rotation(0, 0, 0).translation(0, 14, 0).scale(0.6F).end()
                .end();
        // Each Aspect item model is a one-line child of the shared base — no per-Aspect display block,
        // so the transforms are authored exactly once and the two model bugs are fixed once.
        for (RegistryObject<Item> trident : ModItems.tridents()) {
            getBuilder(ForgeRegistries.ITEMS.getKey(trident.get()).getPath()).parent(base);
        }
    }
}
