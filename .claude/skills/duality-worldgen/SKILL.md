---
name: duality-worldgen
description: Duality-specific development workflow. Use when working on worldgen systems in the Duality Forge 1.20.1 project.
---

# duality-worldgen

This skill is part of the Duality Minecraft Forge 1.20.1 development skill set.

## Mandatory Rules

- Inspect the existing repository before modifying code.
- Reuse existing Duality systems and abstractions.
- Do not redesign architecture unless explicitly requested.
- Do not introduce Fabric.
- Do not use Mixins.
- Do not use reflection.
- Do not invent APIs, classes, registries, events, or methods.
- Preserve existing package structure.
- Maintain client/server separation.
- Verify changes with the existing test/build infrastructure.

## Workflow

Before implementation:
1. Identify the existing system responsible for the task.
2. Inspect relevant classes, registries, events, data flow, and configuration.
3. Identify dependencies and callers.
4. Determine the smallest compatible implementation.

During implementation:
1. Modify existing systems where appropriate.
2. Avoid duplicate managers, registries, or parallel implementations.
3. Keep responsibilities modular.
4. Preserve existing behavior outside the requested change.

After implementation:
1. Compile.
2. Run relevant tests.
3. Inspect the final diff.
4. Check for accidental architecture changes.
5. Report exactly what was changed and what was verified.

## Repository

Project root:

E:\project\Duality\forge-1.20.1-47.4.22-mdk

Minecraft:
Forge 1.20.1

Use the actual repository as the source of truth.
