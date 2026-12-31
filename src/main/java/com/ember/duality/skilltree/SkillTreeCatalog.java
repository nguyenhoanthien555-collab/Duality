package com.ember.duality.skilltree;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Pure, Minecraft-free catalog defining the 6 sequential nodes (Nodes 0..4 passives + Node 5
 * Capstone Ultimate) for all 12 committed Anime Skill Tree branches.
 *
 * <p>Every branch totals 14 Skill Points ({@code 1 + 2 + 2 + 2 + 3 + 4 = 14 SP}), ensuring steady
 * progression from early commitment to Capstone awakening without infinite stat inflation.</p>
 */
public final class SkillTreeCatalog {

    public static final int NODES_PER_BRANCH = 6;
    public static final int CAPSTONE_NODE_INDEX = 5;

    /** Immutable definition for one node on a branch ladder. */
    public record SkillNodeDef(
            int index,
            String title,
            String statSummary,
            String detail,
            int costSp,
            boolean isCapstone
    ) {}

    private static final Map<AnimeBranchId, List<SkillNodeDef>> CATALOG = new EnumMap<>(AnimeBranchId.class);

    static {
        register(AnimeBranchId.BLACK_FLASH, List.of(
                node(0, "Cursed Impact",
                        "+4% Attack Damage",
                        "Condenses cursed force into every melee strike for heavier raw impact.", 1),
                node(1, "Divergent Tempo",
                        "+6% Attack Speed",
                        "Sharpens follow-through cadence so consecutive blows chain faster.", 2),
                node(2, "Spatial Distortion",
                        "+6% Crit Chance",
                        "Aligns impact timing within a fraction of a heartbeat to trigger spatial crits.", 2),
                node(3, "Iron Knuckle Guard",
                        "+2.0 Max Health, +10% Knockback Resist",
                        "Hardens body stance to trade blows at point-blank range without flinching.", 2),
                node(4, "Zone of the Chosen",
                        "+6% Attack Damage, +6% Crit Chance",
                        "Enters heightened combat clarity where strikes strike harder and crit far more reliably.", 3),
                capstone("Black Flash",
                        "Ultimate: Crimson-Black Spatial Strike (32 Mana, 9s CD)",
                        "Channel cursed distortion for a devastating crimson-black shockwave blow that fractures impact space.", 4)
        ));

        register(AnimeBranchId.HEAVENLY_FLASH, List.of(
                node(0, "Zero-Cursed Agility",
                        "+4% Move Speed, +14% Dash Range",
                        "Hones physical reflexes to extend Phantom Flash Dash reach to 5.15 blocks.", 1),
                node(1, "Flash Step Cadence",
                        "-12% Dash Cooldown, +5% Attack Speed",
                        "Tightens footwork recovery for faster Phantom Flash cycling and quicker swings.", 2),
                node(2, "Inverted Fang",
                        "+8% Armor Pierce, +4% Attack Damage, +24% Dash Range",
                        "Strikes through armored guard cleanly while pushing dash reach to 5.60 blocks.", 2),
                node(3, "Air Walk Mastery",
                        "+1 Max Air-Step, +5% Move Speed",
                        "Kicks off thin air a second time before landing to outmaneuver aerial threats.", 2),
                node(4, "Predator's Zero-Presence",
                        "+1 Max Dash Charge, -22% Dash Cooldown, +33% Dash Range",
                        "Stores a second Phantom Flash charge and extends burst stride to 6.00 blocks.", 3),
                capstone("Heavenly Flash",
                        "Ultimate: Peak Phantom Dash + Delayed Spatial Cut (28 Mana, 7s CD)",
                        "Peaks Phantom Flash (2 Charges, 2 Air-Steps, 6.5b Range, -25% CD) with delayed cuts on every dash-through and a high-speed cleave.", 4)
        ));

        register(AnimeBranchId.HOLLOW_COLLAPSE, List.of(
                node(0, "Six Eyes Insight",
                        "+20 Max Mana",
                        "Refines mana efficiency to widen your arcane reserve.", 1),
                node(1, "Limitless Flow",
                        "+10% Mana Regen",
                        "Maintains continuous spatial energy circulation during sustained casting.", 2),
                node(2, "Blue Attraction",
                        "+8% Spell Power",
                        "Compresses attractive force around every elemental spell to amplify output.", 2),
                node(3, "Red Repulsion",
                        "-8% Skill Cooldown, +20 Max Mana",
                        "Accelerates spell turnover and expands maximum mana for heavy techniques.", 2),
                node(4, "Infinite Void Pulse",
                        "+10% Spell Power, +10% Mana Regen",
                        "Surges arcane authority to sustain rapid high-output spell barrages.", 3),
                capstone("Hollow Collapse",
                        "Ultimate: Convergent Singularity Beam (70 Mana, 16s CD)",
                        "Fuse Azure and Crimson spheres into an erasing violet singularity that tears through a forward corridor.", 4)
        ));

        register(AnimeBranchId.GETSUGA_ECLIPSE, List.of(
                node(0, "Spiritual Pressure",
                        "+5% Attack Damage",
                        "Radiates dense blade pressure that deepens every slash.", 1),
                node(1, "Flash Blade Rhythm",
                        "+7% Attack Speed",
                        "Accelerates greatsword and katana arcs into fluid high-speed combinations.", 2),
                node(2, "Crescent Edge",
                        "+8% Armor Pierce",
                        "Sharpens spiritual blade aura to carve cleanly through armored foes.", 2),
                node(3, "Hollow Mask Surge",
                        "+5% Move Speed, +5% Crit Chance",
                        "Taps unstable eclipse resonance for swift closing speed and lethal crits.", 2),
                node(4, "Final Eclipse Focus",
                        "+7% Attack Damage, +6% Armor Pierce",
                        "Compresses moonlit shadow onto the blade edge for decisive executions.", 3),
                capstone("Getsuga Eclipse",
                        "Ultimate: Crimson-Black Crescent Wave (45 Mana, 10s CD)",
                        "Unleash a towering crimson-black lunar arc that cleaves straight through all enemies ahead.", 4)
        ));

        register(AnimeBranchId.SENBONZAKURA_BLOOM, List.of(
                node(0, "Petal Poise",
                        "+5% Attack Speed",
                        "Refines blade balance into effortless, continuous strike tempo.", 1),
                node(1, "Graceful Step",
                        "+5% Move Speed, +15 Max Mana",
                        "Glides across the battlefield while storing refined spiritual energy.", 2),
                node(2, "Thousand Edge Precision",
                        "+7% Spell Power, +5% Crit Chance",
                        "Guides countless micro-blades toward exposed weak points.", 2),
                node(3, "Scatter Cadence",
                        "-10% Skill Cooldown",
                        "Reforms scattered petals swiftly so active skills return sooner.", 2),
                node(4, "Kageyoshi Resonance",
                        "+8% Attack Speed, +8% Spell Power",
                        "Harmonizes martial speed and spell potency in a sweeping blossom rhythm.", 3),
                capstone("Senbonzakura Bloom",
                        "Ultimate: Razor Sakura Petal Storm (55 Mana, 13s CD)",
                        "Dissolve your weapon into a radiant vortex of razor petals that continuously shreds surrounding enemies.", 4)
        ));

        register(AnimeBranchId.RASENSHURIKEN_SPIRAL, List.of(
                node(0, "Chakra Wellspring",
                        "+25 Max Mana",
                        "Awakens an abundant reserve of swirling spiritual energy.", 1),
                node(1, "Wind Nature Rotation",
                        "+8% Reaction Damage",
                        "Infuses shearing wind currents to amplify elemental reaction detonations.", 2),
                node(2, "Sage Momentum",
                        "+5% Move Speed, +8% Mana Regen",
                        "Draws ambient energy while moving for swift repositions and steady mana recovery.", 2),
                node(3, "Spiral Compression",
                        "+8% Spell Power, +6% Armor Pierce",
                        "Spins attacks to microscopic sharpness that punches through enemy defenses.", 2),
                node(4, "Six Paths Surge",
                        "+12% Reaction Damage, +15 Max Mana",
                        "Pushes elemental reaction resonance to peak destructive output.", 3),
                capstone("Rasenshuriken",
                        "Ultimate: Expanding Wind Vortex Dome (65 Mana, 15s CD)",
                        "Hurl a shrieking wind-chakra shuriken that erupts into a cellular-rending vortex dome on impact.", 4)
        ));

        register(AnimeBranchId.CHIDORI_RAIKIRI, List.of(
                node(0, "Lightning Conduit",
                        "+5% Move Speed",
                        "Stimulates nerve pathways with crisp current for explosive footwork.", 1),
                node(1, "Piercing Current",
                        "+10% Armor Pierce",
                        "Focuses crackling voltage to puncture heavy armor plating.", 2),
                node(2, "Sharingan Read",
                        "+8% Crit Chance",
                        "Tracks enemy openings with razor-sharp kinetic prediction.", 2),
                node(3, "High-Voltage Tempo",
                        "+7% Attack Speed, -6% Skill Cooldown",
                        "Overclocks attack speed and technique recovery in close skirmishes.", 2),
                node(4, "Raikiri Overdrive",
                        "+8% Armor Pierce, +7% Crit Chance",
                        "Condenses thousand-bird lightning into lethal precision thrusts.", 3),
                capstone("Chidori Raikiri",
                        "Ultimate: Thousand-Bird Lightning Surge (48 Mana, 11s CD)",
                        "Dash forward with a blinding lance of concentrated lightning that pierces targets and triggers shockwaves.", 4)
        ));

        register(AnimeBranchId.SOLAR_JUDGMENT, List.of(
                node(0, "Sun-Breathing Poise",
                        "+4% Attack Damage, +4% Attack Speed",
                        "Unifies breathing rhythm with clean, relentless swordsmanship.", 1),
                node(1, "See-Through World",
                        "+7% Crit Chance",
                        "Perceives muscle flow and vital points before the blade even arcs.", 2),
                node(2, "Solar Flame Edge",
                        "+8% Reaction Damage, +5% Move Speed",
                        "Carries blazing momentum that empowers elemental reactions on contact.", 2),
                node(3, "Judgement Precision",
                        "+8% Armor Pierce, -6% Skill Cooldown",
                        "Parts defenses cleanly while keeping active techniques flowing.", 2),
                node(4, "Thirteenth Form Mastery",
                        "+6% Attack Damage, +8% Crit Chance",
                        "Links every stance into a seamless golden storm of critical slashes.", 3),
                capstone("Solar Judgment",
                        "Ultimate: Golden Dimensional Cut Lattice (58 Mana, 13s CD)",
                        "Draw and sheath in a blinding instant, slicing space into a golden lattice of radiant dimensional cuts.", 4)
        ));

        register(AnimeBranchId.CONQUEROR_WRATH, List.of(
                node(0, "Haki Willpower",
                        "+2.0 Max Health, +10% Knockback Resist",
                        "Anchors your stance with sheer conquering resolve.", 1),
                node(1, "Armament Coating",
                        "+6% Attack Damage",
                        "Coats weapons and strikes in hardened black-crimson force.", 2),
                node(2, "Advanced Infusion",
                        "+8% Armor Pierce, +2.0 Max Health",
                        "Projects internal destruction past outer armor while fortifying vitality.", 2),
                node(3, "Unbending Presence",
                        "+15% Knockback Resist, +5% Crit Chance",
                        "Refuses to yield ground and punishes openings with crushing blows.", 2),
                node(4, "Supreme King Clash",
                        "+8% Attack Damage, +2.0 Max Health",
                        "Commands overwhelming physical dominance in prolonged boss duels.", 3),
                capstone("Conqueror's Wrath",
                        "Ultimate: Supreme King Haki Shockwave (55 Mana, 13s CD)",
                        "Unleash a radial black-crimson lightning tempest that shatters enemy footing and crushes nearby foes.", 4)
        ));

        register(AnimeBranchId.AZURE_LOTUS_DOMAIN, List.of(
                node(0, "Qi Foundation",
                        "+25 Max Mana",
                        "Establishes a serene dantian core that deepens total mana capacity.", 1),
                node(1, "Nascent Circulation",
                        "+12% Mana Regen",
                        "Harmonizes ambient spiritual qi for rapid passive mana restoration.", 2),
                node(2, "Sword Array Harmony",
                        "-8% Skill Cooldown, +6% Spell Power",
                        "Orders flying sword-light formations for swift, potent casting cycles.", 2),
                node(3, "Lotus Spirit Guard",
                        "+2.0 Max Health, +15 Max Mana",
                        "Surrounds the meridian core with protective jade-azure vitality.", 2),
                node(4, "Immortal Domain Resonance",
                        "+12% Mana Regen, -8% Skill Cooldown",
                        "Sustains near-perpetual spiritual circulation for relentless domain control.", 3),
                capstone("Azure Lotus Domain",
                        "Ultimate: Spirit Lotus Sword Array (65 Mana, 16s CD)",
                        "Unfurl a luminous jade-azure lotus array overhead that rains spirit-sword judgment across the domain.", 4)
        ));

        register(AnimeBranchId.EQUINOX_FURY_LOTUS, List.of(
                node(0, "Heavenly Flame Seed",
                        "+8% Reaction Damage",
                        "Kindles a volatile flame core that intensifies every elemental reaction.", 1),
                node(1, "Lotus Alchemy",
                        "+7% Spell Power, +15 Max Mana",
                        "Refines dual-essence spirit fire to empower spells and expand mana.", 2),
                node(2, "Dual Flame Fusion",
                        "+10% Reaction Damage",
                        "Blends opposing essences into unstable, high-yield reaction bursts.", 2),
                node(3, "Ember Circulation",
                        "+8% Mana Regen, -6% Skill Cooldown",
                        "Recycles residual heat into faster mana recovery and shorter cooldowns.", 2),
                node(4, "Equinox Conflagration",
                        "+10% Spell Power, +10% Reaction Damage",
                        "Pushes fused heavenly flames to blazing cataclysmic intensity.", 3),
                capstone("Equinox Fury Lotus",
                        "Ultimate: Twin-Flame Cataclysm Lotus (65 Mana, 15s CD)",
                        "Condense twin violet-amber flames into a spinning lotus that erupts in a massive elemental detonation.", 4)
        ));

        register(AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR, List.of(
                node(0, "Immortal Marrow",
                        "+4.0 Max Health",
                        "Tempers bone and blood to endure devastating blows.", 1),
                node(1, "Adamantine Stance",
                        "+15% Knockback Resist, +4% Attack Damage",
                        "Stands immovable beneath titanic impacts while striking back harder.", 2),
                node(2, "Golden Qi Meridians",
                        "+20 Max Mana, +6% Spell Power",
                        "Awakens sovereign golden qi to fuel hybrid martial and arcane might.", 2),
                node(3, "Sovereign Physique",
                        "+4.0 Max Health, +15% Knockback Resist",
                        "Elevates bodily resilience to sovereign vanguard durability.", 2),
                node(4, "Astral Vessel Awakening",
                        "+6% Attack Damage, +6% Spell Power",
                        "Channel radiant astral weight into both weapon strikes and spell bursts.", 3),
                capstone("Sovereign Astral Avatar",
                        "Ultimate: Golden Astral Colossus Strike (60 Mana, 18s CD)",
                        "Manifest a towering golden astral avatar overhead to deliver a heaven-splitting sovereign smash.", 4)
        ));
    }

    private SkillTreeCatalog() {}

    private static void register(AnimeBranchId branch, List<SkillNodeDef> nodes) {
        if (nodes.size() != NODES_PER_BRANCH) {
            throw new IllegalStateException("Branch " + branch + " must define exactly " + NODES_PER_BRANCH + " nodes");
        }
        CATALOG.put(branch, List.copyOf(nodes));
    }

    private static SkillNodeDef node(int index, String title, String statSummary, String detail, int costSp) {
        return new SkillNodeDef(index, title, statSummary, detail, costSp, false);
    }

    private static SkillNodeDef capstone(String title, String statSummary, String detail, int costSp) {
        return new SkillNodeDef(CAPSTONE_NODE_INDEX, title, statSummary, detail, costSp, true);
    }

    /** Returns the 6 immutable node definitions for {@code branch}, or an empty list if null. */
    public static List<SkillNodeDef> nodesOf(AnimeBranchId branch) {
        if (branch == null) {
            return Collections.emptyList();
        }
        return CATALOG.getOrDefault(branch, Collections.emptyList());
    }

    /** Returns the node at {@code index} ({@code 0..5}) for {@code branch}, or {@code null} if invalid. */
    public static SkillNodeDef nodeOf(AnimeBranchId branch, int index) {
        if (branch == null || index < 0 || index >= NODES_PER_BRANCH) {
            return null;
        }
        List<SkillNodeDef> list = CATALOG.get(branch);
        return list != null && index < list.size() ? list.get(index) : null;
    }

    /** Returns total Skill Points required to unlock all 6 nodes on {@code branch}. */
    public static int totalCost(AnimeBranchId branch) {
        int sum = 0;
        for (SkillNodeDef def : nodesOf(branch)) {
            sum += def.costSp();
        }
        return sum;
    }

    /** Convenience lookup for one node's SP cost, or {@code Integer.MAX_VALUE} when invalid. */
    public static int nodeCost(AnimeBranchId branch, int index) {
        SkillNodeDef def = nodeOf(branch, index);
        return def != null ? def.costSp() : Integer.MAX_VALUE;
    }
}
