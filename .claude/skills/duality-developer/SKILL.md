# Duality Developer Skill

## Purpose

Maintain and develop the Duality Minecraft Forge 1.20.1 mod.

## Project Rules

- Never redesign existing architecture.
- Never replace Forge with another loader.
- Never use Mixins.
- Never use reflection.
- Avoid breaking existing APIs.
- Preserve existing package structure.

## Architecture Knowledge

Duality contains:

- Boss Framework
- Elite Mob System
- Combat Intelligence
- Artifact System
- Relic System
- Alignment System
- Player Progression
- Living Codex
- World Events
- UI Framework
- VFX Framework
- Sound Framework

## Development Workflow

Before changing code:

1. Inspect existing classes.
2. Understand dependencies.
3. Check registries.
4. Check Forge event flow.
5. Check client/server separation.

## Coding Style

- Use clear class responsibility.
- Prefer managers/services.
- Avoid giant classes.
- Keep systems modular.

## Debugging

When fixing bugs:

1. Reproduce issue.
2. Locate responsible system.
3. Check event listeners.
4. Check data flow.
5. Apply minimal fix.

## Verification

Never claim a class exists without reading the file.
Never invent APIs.
Always inspect the repository.