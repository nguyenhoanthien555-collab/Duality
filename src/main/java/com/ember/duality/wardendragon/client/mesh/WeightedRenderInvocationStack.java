package com.ember.duality.wardendragon.client.mesh;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Per-render traversal state for final-root weighted mesh emission.
 *
 * <p>An invocation's contract splits into a MODEL-DERIVED half — the top-level bone set, the
 * expected-bone set (a full skeleton recursion with cycle/duplicate detection), and the bone-count
 * match — and a FRAME half (visited bones, completed roots, the emit-once flag). The model-derived
 * half is a pure function of the baked model and bone count, so it is cached in a single
 * identity-keyed slot: BEFORE, every dragon's every frame rebuilt both identity sets and re-ran
 * the 111-bone recursion; CHANGE, the sets are rebuilt only when the model instance or bone count
 * changes — a reload installs a new {@code WeightedMeshData} and GeckoLib rebakes into a new
 * {@link BakedGeoModel}, which misses the slot and revalidates fully. WHY SAFE: the cached sets
 * are read-only for their whole lifetime (invocations only ever {@code contains} them — mutation
 * goes to the per-invocation visited/completed sets), each invocation captures the contract
 * OBJECT rather than the slot, so nested invocations over different models stay isolated, and the
 * render thread is the only caller. EXPECTED BENEFIT: the second-heaviest audited per-frame cost
 * (two identity-set allocations plus a full skeleton walk per dragon per frame) drops to one
 * identity comparison on the steady path.
 */
public final class WeightedRenderInvocationStack {
    private final Deque<Invocation> active = new ArrayDeque<>();
    private ModelContract contract;

    public Invocation begin(BakedGeoModel model, int expectedBoneCount,
            boolean reRender) {
        Invocation invocation = new Invocation(this,
                contractFor(model, expectedBoneCount), reRender);
        active.push(invocation);
        return invocation;
    }

    private ModelContract contractFor(BakedGeoModel model, int expectedBoneCount) {
        if (contract == null || contract.model != model
                || contract.boneCount != expectedBoneCount) {
            contract = new ModelContract(model, expectedBoneCount);
        }
        return contract;
    }

    public Invocation current() {
        Invocation invocation = active.peek();
        if (invocation == null) {
            throw new IllegalStateException("No active weighted render invocation");
        }
        return invocation;
    }

    public boolean isEmpty() {
        return active.isEmpty();
    }

    private void close(Invocation invocation) {
        if (active.peek() != invocation) {
            throw new IllegalStateException(
                    "Weighted render invocations must close in stack order");
        }
        active.pop();
    }

    private static void collect(GeoBone bone, Set<GeoBone> result) {
        if (!result.add(bone)) {
            throw new IllegalArgumentException(
                    "Weighted render model contains a cycle or reused bone '"
                            + bone.getName() + "'");
        }
        for (GeoBone child : bone.getChildBones()) {
            collect(child, result);
        }
    }

    private static Set<GeoBone> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    /**
     * The model-derived, immutable-after-construction half of the traversal contract. Never
     * mutates after the constructor: invocations only read it, so one contract instance can be
     * shared by every frame (and by nested invocations) that renders the same model.
     */
    private static final class ModelContract {
        private final BakedGeoModel model;
        private final int boneCount;
        private final Set<GeoBone> topLevelBones;
        private final Set<GeoBone> expectedBones;

        private ModelContract(BakedGeoModel model, int expectedBoneCount) {
            Objects.requireNonNull(model, "model");
            if (expectedBoneCount <= 0) {
                throw new IllegalArgumentException(
                        "Expected bone count must be positive");
            }
            this.model = model;
            this.boneCount = expectedBoneCount;
            this.topLevelBones = identitySet();
            this.topLevelBones.addAll(model.topLevelBones());
            if (topLevelBones.isEmpty()) {
                throw new IllegalArgumentException(
                        "Weighted render model must have a top-level bone");
            }
            if (topLevelBones.size() != model.topLevelBones().size()) {
                throw new IllegalArgumentException(
                        "Weighted render model repeats a top-level bone");
            }
            this.expectedBones = identitySet();
            for (GeoBone root : model.topLevelBones()) {
                collect(root, expectedBones);
            }
            if (expectedBones.size() != expectedBoneCount) {
                throw new IllegalArgumentException("Expected " + expectedBoneCount
                        + " model bones, found " + expectedBones.size());
            }
        }
    }

    public static final class Invocation implements AutoCloseable {
        private final WeightedRenderInvocationStack owner;
        private final ModelContract contract;
        private final Set<GeoBone> completedTopLevelBones;
        private final Set<GeoBone> visitedBones;
        private final boolean reRender;
        private boolean emitted;
        private boolean closed;

        private Invocation(WeightedRenderInvocationStack owner,
                ModelContract contract, boolean reRender) {
            this.owner = owner;
            this.contract = contract;
            this.completedTopLevelBones = identitySet();
            this.visitedBones = identitySet();
            this.reRender = reRender;
        }

        public void visit(GeoBone bone) {
            requireOpen();
            Objects.requireNonNull(bone, "bone");
            if (!contract.expectedBones.contains(bone)) {
                throw new IllegalStateException("Unexpected bone '" + bone.getName()
                        + "' entered weighted traversal");
            }
            if (!visitedBones.add(bone)) {
                throw new IllegalStateException("Bone '" + bone.getName()
                        + "' was traversed more than once");
            }
        }

        public boolean afterBone(GeoBone bone) {
            requireOpen();
            Objects.requireNonNull(bone, "bone");
            if (!visitedBones.contains(bone)) {
                throw new IllegalStateException("Bone '" + bone.getName()
                        + "' returned before it was visited");
            }
            if (!contract.topLevelBones.contains(bone)) {
                return false;
            }
            if (!completedTopLevelBones.add(bone)) {
                throw new IllegalStateException("Top-level bone '" + bone.getName()
                        + "' returned more than once");
            }
            if (completedTopLevelBones.size() != contract.topLevelBones.size()) {
                return false;
            }
            if (visitedBones.size() != contract.boneCount) {
                throw new IllegalStateException("Expected " + contract.boneCount
                        + " same-frame bones, visited " + visitedBones.size());
            }
            if (reRender) {
                return false;
            }
            if (emitted) {
                throw new IllegalStateException(
                        "Weighted mesh already emitted for this invocation");
            }
            emitted = true;
            return true;
        }

        public int visitedBoneCount() {
            return visitedBones.size();
        }

        @Override
        public void close() {
            requireOpen();
            owner.close(this);
            closed = true;
        }

        private void requireOpen() {
            if (closed) {
                throw new IllegalStateException(
                        "Weighted render invocation is already closed");
            }
        }
    }
}
