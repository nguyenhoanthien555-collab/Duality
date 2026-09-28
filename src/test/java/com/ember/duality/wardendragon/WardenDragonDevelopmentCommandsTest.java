package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;

import net.minecraft.commands.CommandSourceStack;
import org.junit.jupiter.api.Test;

class WardenDragonDevelopmentCommandsTest {
    @Test
    void disabledRegistrationAddsNoCommandNode() {
        CommandDispatcher<CommandSourceStack> dispatcher =
                new CommandDispatcher<>();
        WardenDragonDevelopmentCommands.register(dispatcher, false);
        assertNull(dispatcher.getRoot().getChild("duality"));
    }

    @Test
    void playValidatesClipBeforeResolvingOrMutatingTarget() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/ember/duality/wardendragon/WardenDragonDevelopmentCommands.java"));
        int play = source.indexOf("private static int play(");
        int clip = source.indexOf("WardenDragonAnimationPreview.clip(name)", play);
        int target = source.indexOf("WardenDragonEntity dragon = dragon(context)",
                play);
        int mutate = source.indexOf("dragon.playDevelopmentAnimation(clip)", play);

        assertTrue(play >= 0 && clip > play);
        assertTrue(target > clip);
        assertTrue(mutate > target);
        assertTrue(source.contains(".requires(source -> source.hasPermission(2))"));
    }

    @Test
    void enabledRegistrationPublishesPlayAndClearBelowExactTarget() {
        CommandDispatcher<CommandSourceStack> dispatcher =
                new CommandDispatcher<>();
        WardenDragonDevelopmentCommands.register(dispatcher, true);

        CommandNode<CommandSourceStack> duality =
                dispatcher.getRoot().getChild("duality");
        assertNotNull(duality);
        CommandNode<CommandSourceStack> dragon =
                duality.getChild("warden_dragon");
        assertNotNull(dragon);
        CommandNode<CommandSourceStack> animation =
                dragon.getChild("animation");
        assertNotNull(animation);
        assertNotNull(animation.getChild("play").getChild("target")
                .getChild("clip"));
        assertNotNull(animation.getChild("clear").getChild("target"));
    }
}
