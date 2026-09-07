# DUALITY ARCHITECTURAL INVARIANTS & DO NOT BREAK CONTRACTS

## 1. Forge 1.20.1-47.4.22 Lifecycle
- Never instantiate items, blocks, or entities outside `DeferredRegister`.
- Keep client-only rendering (`@OnlyIn(Dist.CLIENT)`, `DistExecutor`) strictly isolated from dedicated server code.

## 2. Server Authority & Determinism
- Server is authoritative for entity capabilities, inventory, and stats.
- 9-element tick decay and 14 elemental reaction detonations must remain deterministic.

## 3. Progression & Economy Integrity
- Holy/Unholy Balance Gauge (-100 to +100) must never exceed defined bounds.
- Relic affinity and dialogue triggers must preserve saved NBT state.
