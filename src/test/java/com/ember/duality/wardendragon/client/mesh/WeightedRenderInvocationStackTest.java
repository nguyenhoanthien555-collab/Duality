package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

class WeightedRenderInvocationStackTest {
    @Test
    void emitsOnceOnlyAfterFinalRootAndCompleteTraversal() {
        GeoBone first = bone(null, "first");
        GeoBone child = bone(first, "child");
        first.getChildBones().add(child);
        GeoBone second = bone(null, "second");
        WeightedRenderInvocationStack stack = new WeightedRenderInvocationStack();

        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(model(first, second), 3, false)) {
            invocation.visit(first);
            invocation.visit(child);
            assertFalse(invocation.afterBone(child));
            assertFalse(invocation.afterBone(first));
            invocation.visit(second);
            assertTrue(invocation.afterBone(second));
            assertThrows(IllegalStateException.class,
                    () -> invocation.afterBone(second));
            assertEquals(3, invocation.visitedBoneCount());
        }

        assertTrue(stack.isEmpty());
    }

    @Test
    void reRenderTraversesButNeverEmits() {
        GeoBone root = bone(null, "root");
        WeightedRenderInvocationStack stack = new WeightedRenderInvocationStack();

        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(model(root), 1, true)) {
            invocation.visit(root);
            assertFalse(invocation.afterBone(root));
        }

        assertTrue(stack.isEmpty());
    }

    @Test
    void incompleteOrDuplicateTraversalFailsClosed() {
        GeoBone root = bone(null, "root");
        GeoBone child = bone(root, "child");
        root.getChildBones().add(child);
        WeightedRenderInvocationStack stack = new WeightedRenderInvocationStack();

        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(model(root), 2, false)) {
            invocation.visit(root);
            assertThrows(IllegalStateException.class,
                    () -> invocation.afterBone(root));
        }
        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(model(root), 2, false)) {
            invocation.visit(root);
            assertThrows(IllegalStateException.class,
                    () -> invocation.visit(root));
        }
    }

    @Test
    void forcedFailureCleansUpAndNestedInvocationsStayIsolated() {
        GeoBone a = bone(null, "a");
        GeoBone b = bone(null, "b");
        WeightedRenderInvocationStack stack = new WeightedRenderInvocationStack();

        assertThrows(IllegalStateException.class, () -> {
            try (WeightedRenderInvocationStack.Invocation ignored =
                    stack.begin(model(a), 1, false)) {
                throw new IllegalStateException("forced");
            }
        });
        assertTrue(stack.isEmpty());

        try (WeightedRenderInvocationStack.Invocation outer =
                stack.begin(model(a), 1, false)) {
            assertEquals(outer, stack.current());
            try (WeightedRenderInvocationStack.Invocation inner =
                    stack.begin(model(b), 1, false)) {
                assertEquals(inner, stack.current());
                inner.visit(b);
                assertTrue(inner.afterBone(b));
            }
            assertEquals(outer, stack.current());
            outer.visit(a);
            assertTrue(outer.afterBone(a));
        }
        assertTrue(stack.isEmpty());
    }

    @Test
    void theModelDerivedContractIsCachedAndAssumesBakeTimeImmutableSkeletons() {
        // The model-derived half of the contract (top-level set, expected-bone set, count match)
        // is cached per (model instance, bone count). The behavioral proof: after one traversal
        // has populated the slot, a mid-life skeleton mutation is NOT re-walked — begin with the
        // original count still succeeds, where a per-frame rebuild would have found the extra
        // bone and failed the count match. This pins the invariant the cache is built on: a
        // BakedGeoModel's bone structure is bake-time immutable.
        GeoBone root = bone(null, "root");
        GeoBone child = bone(root, "child");
        root.getChildBones().add(child);
        BakedGeoModel baked = model(root);
        WeightedRenderInvocationStack stack = new WeightedRenderInvocationStack();
        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(baked, 2, false)) {
            invocation.visit(root);
            invocation.visit(child);
            assertTrue(invocation.afterBone(root));
        }

        GeoBone lateBone = bone(child, "late");
        child.getChildBones().add(lateBone);
        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(baked, 2, false)) {
            invocation.visit(root);
            invocation.visit(child);
            assertThrows(IllegalStateException.class, () -> invocation.visit(lateBone),
                    "the cached contract does not know a bone the bake never contained");
            assertTrue(invocation.afterBone(root),
                    "the original two-bone traversal still completes - the mutation is invisible");
        }
    }

    @Test
    void aBoneCountChangeRevalidatesAndAFailedBeginLeavesTheStackUsable() {
        GeoBone root = bone(null, "root");
        GeoBone child = bone(root, "child");
        root.getChildBones().add(child);
        BakedGeoModel baked = model(root);
        WeightedRenderInvocationStack stack = new WeightedRenderInvocationStack();
        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(baked, 2, false)) {
            invocation.visit(root);
            invocation.visit(child);
            assertTrue(invocation.afterBone(root));
        }

        // The bone count is part of the cache key: a count that no longer matches the model
        // forces a full revalidation, which fails loudly instead of trusting the cached sets.
        assertThrows(IllegalArgumentException.class,
                () -> stack.begin(baked, 3, false),
                "a bone-count change must re-walk the model, and the mismatch must stay loud");
        try (WeightedRenderInvocationStack.Invocation invocation =
                stack.begin(baked, 2, false)) {
            invocation.visit(root);
            invocation.visit(child);
            assertTrue(invocation.afterBone(root),
                    "a failed begin must not poison the stack or the cached contract");
        }
    }

    private static GeoBone bone(GeoBone parent, String name) {
        GeoBone bone = new GeoBone(parent, name, null, null, null, null);
        bone.setTrackingMatrices(true);
        return bone;
    }

    private static BakedGeoModel model(GeoBone... roots) {
        return new BakedGeoModel(List.of(roots), null);
    }
}
