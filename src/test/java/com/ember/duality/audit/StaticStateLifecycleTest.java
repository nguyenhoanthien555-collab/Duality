package com.ember.duality.audit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every entity-keyed or entity-id-keyed static table must have a lifecycle: an entry's owner
 * eventually leaves the level, dies, or the client disconnects — and the table must follow. The
 * audit found three tables whose cleanup existed as intent (an unused clear(), a javadoc saying
 * "called on disconnect") but was never wired, plus two skill-AI tables with no eviction at all.
 */
@DisplayName("Static entity tables are cleaned when their entity goes away")
class StaticStateLifecycleTest {
    private static final Path RENDERER_MANAGER = Path.of("src", "main", "java", "com",
            "ember", "duality", "client", "RendererManager.java");
    private static final Path MONSTER_CACHE = Path.of("src", "main", "java", "com",
            "ember", "duality", "element", "network", "ClientElementalMonsterCache.java");
    private static final Path AI_MANAGER = Path.of("src", "main", "java", "com",
            "ember", "duality", "element", "ai", "ElementAiManager.java");

    @Test
    @DisplayName("blade marks are cleared on disconnect, next to the LegendaryStacks precedent")
    void bladeMarksClearOnDisconnect() throws IOException {
        String source = Files.readString(RENDERER_MANAGER);
        int stacks = source.indexOf("LegendaryStacksClientData.reset();");
        int marks = source.indexOf("BladeMarksClientData.clear();");
        assertTrue(marks > stacks && stacks >= 0,
                "the mark store clears in the central logout hook, right after the identical "
                        + "counter-board case it copies — marks are only synced on change, so a "
                        + "mark left standing at disconnect would read as real in the next world");
        // And the clear sits inside the LoggingOut handler, not the dimension-change one:
        // entity ids are session-unique and marks of entities left behind stay true.
        int logout = source.indexOf("onClientLogout(ClientPlayerNetworkEvent.LoggingOut");
        int dimension = source.indexOf("onDimensionChange");
        assertTrue(logout >= 0 && dimension > logout,
                "the central hook file still has its logout and dimension-change handlers");
        assertTrue(source.substring(logout, dimension).contains("BladeMarksClientData.clear();"),
                "the mark clear is on the logout path, not the dimension-change path");
    }

    @Test
    @DisplayName("the elemental-monster view cache has its sibling's full lifecycle")
    void monsterCacheHasLeaveAndLogoutHooks() throws IOException {
        String source = Files.readString(MONSTER_CACHE);
        assertTrue(source.contains("@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)"),
                "the cache subscribes on the client bus like its sibling ClientElementCache");
        assertTrue(source.contains("onEntityLeaveLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent"),
                "an entity leaving the client level drops its view — the server only re-sends on "
                        + "change, so nobody else would ever remove it");
        assertTrue(source.contains("remove(event.getEntity().getId());"),
                "the leave hook removes by entity id, the table's own key");
        assertTrue(source.contains("onLoggingOut(ClientPlayerNetworkEvent.LoggingOut"),
                "disconnect clears the table — its own javadoc promised this and nothing called it");
    }

    @Test
    @DisplayName("mob death / level-leave evicts the skill-AI tables, not just the decision cache")
    void skillAiTablesEvictedOnEntityGone() throws IOException {
        String source = Files.readString(AI_MANAGER);
        for (String handler : new String[]{"onLivingDeath", "onEntityLeaveLevel"}) {
            int at = source.indexOf(handler + "(");
            assertTrue(at >= 0, handler + " exists");
            String body = source.substring(at, source.indexOf('}', at));
            assertTrue(body.contains("ElementAiManager.forget") || body.contains("forget(event"),
                    handler + " still forgets the AI memory");
            assertTrue(body.contains("ElementBehaviorManager.clear("),
                    handler + " still clears behavior state");
            assertTrue(body.contains("ElementSkillMemory.clear("),
                    handler + " evicts the skill memory — ENTITY_MEMORIES decays counters but "
                            + "never removes a despawned mob's entry");
            assertTrue(body.contains("ElementSkillBrain.forget("),
                    handler + " evicts the skill brain's decision cache and expiry row");
        }
    }
}
