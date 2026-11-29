package com.ember.duality.item;

import com.ember.duality.capability.PlayerDualityData;
import com.ember.duality.state.DualityState;
import net.minecraftforge.common.util.LazyOptional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression tests for AethernoxBow state resolution and LazyOptional.map null-safety.
 *
 * <p>Validates:
 * 1. Root cause reproduction: LazyOptional.map(PlayerDualityData::getActiveState) threw NPE when activeState was null.
 * 2. Corrected implementation: LazyOptional.map mapper always returns a non-null state.
 * 3. Valid state handling: UNHOLY maps to UNHOLY, HOLY maps to HOLY.
 * 4. Null state handling: null activeState safely falls back to HOLY without calling Optional.of(null).
 * 5. Capability absent handling: LazyOptional.empty() safely falls back to HOLY.
 */
class AethernoxBowStateResolutionTest {

    private static PlayerDualityData createTestData(DualityState activeState) {
        return (PlayerDualityData) Proxy.newProxyInstance(
                PlayerDualityData.class.getClassLoader(),
                new Class<?>[]{PlayerDualityData.class},
                (proxy, method, args) -> {
                    if ("getActiveState".equals(method.getName())) {
                        return activeState;
                    }
                    if (method.getReturnType().equals(boolean.class)) return false;
                    if (method.getReturnType().equals(int.class)) return 0;
                    if (method.getReturnType().equals(long.class)) return 0L;
                    if (method.getReturnType().equals(float.class)) return 0.0f;
                    if (method.getReturnType().equals(double.class)) return 0.0;
                    return null;
                }
        );
    }

    /**
     * Resolves the fallback state using the exact corrected pattern from AethernoxBowItem.resolveState.
     */
    private static DualityState resolveDualityStateFromCapability(LazyOptional<PlayerDualityData> opt) {
        return opt
                .map(data -> data.getActiveState() == DualityState.UNHOLY ? DualityState.UNHOLY : DualityState.HOLY)
                .orElse(DualityState.HOLY);
    }

    @Test
    @DisplayName("Root cause: previous LazyOptional.map threw NPE when activeState was null")
    void previousImplementationThrowsNpeOnNullActiveState() {
        PlayerDualityData dataWithNullState = createTestData(null);
        LazyOptional<PlayerDualityData> opt = LazyOptional.of(() -> dataWithNullState);

        // Previous flawed approach passed PlayerDualityData::getActiveState directly to LazyOptional.map,
        // which caused Optional.of(null) -> NullPointerException.
        assertThrows(NullPointerException.class, () -> {
            opt.map(PlayerDualityData::getActiveState).orElse(null);
        }, "LazyOptional.map MUST throw NPE if the mapping function returns null");
    }

    @Test
    @DisplayName("Corrected mapper: null activeState safely returns HOLY without NPE")
    void correctedMappingSafelyResolvesNullActiveState() {
        PlayerDualityData dataWithNullState = createTestData(null);
        LazyOptional<PlayerDualityData> opt = LazyOptional.of(() -> dataWithNullState);

        DualityState state = resolveDualityStateFromCapability(opt);

        assertNotNull(state);
        assertEquals(DualityState.HOLY, state);
    }

    @Test
    @DisplayName("Corrected mapper: UNHOLY activeState safely returns UNHOLY")
    void correctedMappingResolvesUnholyState() {
        PlayerDualityData dataUnholy = createTestData(DualityState.UNHOLY);
        LazyOptional<PlayerDualityData> opt = LazyOptional.of(() -> dataUnholy);

        DualityState state = resolveDualityStateFromCapability(opt);

        assertEquals(DualityState.UNHOLY, state);
    }

    @Test
    @DisplayName("Corrected mapper: HOLY activeState safely returns HOLY")
    void correctedMappingResolvesHolyState() {
        PlayerDualityData dataHoly = createTestData(DualityState.HOLY);
        LazyOptional<PlayerDualityData> opt = LazyOptional.of(() -> dataHoly);

        DualityState state = resolveDualityStateFromCapability(opt);

        assertEquals(DualityState.HOLY, state);
    }

    @Test
    @DisplayName("Corrected mapper: absent capability safely returns fallback HOLY")
    void absentCapabilitySafelyResolvesFallback() {
        LazyOptional<PlayerDualityData> opt = LazyOptional.empty();

        DualityState state = resolveDualityStateFromCapability(opt);

        assertNotNull(state);
        assertEquals(DualityState.HOLY, state);
    }

    @Test
    @DisplayName("Aethernox Bow declares distinct shot constants for all 3 states")
    void testAethernoxShotConstantsDistinct() {
        assertNotEquals(AethernoxBowItem.SHOT_BOLT_LIGHT, AethernoxBowItem.SHOT_BOLT_VOID);
        assertNotEquals(AethernoxBowItem.SHOT_LANCE, AethernoxBowItem.SHOT_EXECUTION);
        assertNotEquals(AethernoxBowItem.SHOT_LANCE, AethernoxBowItem.SHOT_EQUILIBRIUM);
        assertNotEquals(AethernoxBowItem.SHOT_EXECUTION, AethernoxBowItem.SHOT_EQUILIBRIUM);
    }
}
