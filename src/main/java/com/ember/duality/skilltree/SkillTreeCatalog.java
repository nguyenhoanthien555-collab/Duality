package com.ember.duality.skilltree;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Pure, Minecraft-free catalog defining the 20 sequential nodes for all 12 committed Anime Skill
 * Tree branches:
 * <ul>
 *   <li>Nodes {@code 0..3}, {@code 5..8}, {@code 10..13}, {@code 15..18}: small base-stat steps.</li>
 *   <li>Node {@code 4} (Level 5), {@code 9} (Level 10), {@code 14} (Level 15): low-damage passive
 *       Milestones with signature VFX/SFX feel tied to each branch's anime identity.</li>
 *   <li>Node {@code 19} (Level 20): Capstone Ultimate synced with the earlier milestones.</li>
 * </ul>
 *
 * <p>Total per branch = {@code 44 SP}
 * ({@code 1+1+1+1+2 + 1+1+2+2+3 + 2+2+2+2+4 + 2+3+3+3+6 = 44 SP}).</p>
 */
public final class SkillTreeCatalog {

    public static final int NODES_PER_BRANCH = 20;
    public static final int MILESTONE_1_INDEX = 4;  // Node 5
    public static final int MILESTONE_2_INDEX = 9;  // Node 10
    public static final int MILESTONE_3_INDEX = 14; // Node 15
    public static final int CAPSTONE_NODE_INDEX = 19; // Node 20

    public enum NodeKind {
        MINOR,
        MILESTONE,
        CAPSTONE
    }

    /** Immutable definition for one node on a branch ladder. */
    public record SkillNodeDef(
            int index,
            String title,
            String statSummary,
            String detail,
            int costSp,
            boolean isCapstone,
            NodeKind kind
    ) {
        public boolean isMilestone() {
            return kind == NodeKind.MILESTONE;
        }
    }

    private static final int[] DEFAULT_COSTS = {
            1, 1, 1, 1, 2,   // Chapter I   (0..4)  = 6 SP
            1, 1, 2, 2, 3,   // Chapter II  (5..9)  = 9 SP
            2, 2, 2, 2, 4,   // Chapter III (10..14)= 12 SP
            2, 3, 3, 3, 6    // Chapter IV  (15..19)= 17 SP  -> Total = 44 SP
    };

    private static final Map<AnimeBranchId, List<SkillNodeDef>> CATALOG = new EnumMap<>(AnimeBranchId.class);

    static {
        register(AnimeBranchId.BLACK_FLASH, List.of(
                minor(0, "Cursed Focus I", "+1.5% Attack Damage", "Steadies cursed flow inside your strike."),
                minor(1, "Divergent Rhythm I", "+2% Attack Speed", "Tightens recovery between consecutive punches."),
                minor(2, "Iron Knuckle I", "+1.0 Max Health", "Conditions forearms for close-range exchanges."),
                minor(3, "Sharp Timing I", "+2% Crit Chance", "Narrows your impact window for cleaner blows."),
                milestone(4, "Blue Spark Resonance",
                        "Milestone: 15% Blue Cursed Pop",
                        "15% chance on melee hit to trigger a delayed blue cursed-energy detonation (modest dmg, crisp spark & chime)."),
                minor(5, "Cursed Focus II", "+1.5% Attack Damage", "Refines cursed density behind each punch."),
                minor(6, "Stance Anchor I", "+5% Knockback Resist", "Roots your footing during heavy trades."),
                minor(7, "Divergent Rhythm II", "+2% Attack Speed", "Links follow-up jabs effortlessly."),
                minor(8, "Sharp Timing II", "+2% Crit Chance", "Pushes cursed output closer to spatial distortion."),
                milestone(9, "Divergent Echo",
                        "Milestone: 22% Dual Spark + 4 Mana",
                        "Upgrades Resonance to 22% with a blue-crimson spark flash, restoring 4 Mana and trimming 0.4s from Ultimate cooldown."),
                minor(10, "Cursed Focus III", "+2% Attack Damage", "Compresses cursed energy tightly at the knuckles."),
                minor(11, "Iron Knuckle II", "+1.0 Max Health", "Hardens core vitality against retaliation."),
                minor(12, "Stance Anchor II", "+5% Knockback Resist", "Holds your line through shockwaves."),
                minor(13, "Sharp Timing III", "+2.5% Crit Chance", "Hones split-second strike synchronization."),
                milestone(14, "Mini-Zone Spark",
                        "Milestone: 28% Black-Red Pop + Zone",
                        "28% chance for a black-crimson crackle burst that grants stacking Mini-Zone (+5% AD & Speed for 4s, max 3 stacks)."),
                minor(15, "Cursed Focus IV", "+2% Attack Damage", "Maintains razor pressure on prolonged duels."),
                minor(16, "Divergent Rhythm III", "+2.5% Attack Speed", "Accelerates brawling cadence near peak state."),
                minor(17, "Iron Knuckle III", "+1.5 Max Health", "Bolsters durability for point-blank combos."),
                minor(18, "Sharp Timing IV", "+2.5% Crit Chance", "Approaches the chosen realm of Black Flash."),
                capstone("Black Flash",
                        "Ultimate: Crimson-Black Spatial Strike (46 Mana, 18s CD)",
                        "Deliver a shattering crimson-black spatial punch (+35% Capstone power) that ignites full Mini-Zone momentum.")
        ));

        register(AnimeBranchId.HEAVENLY_FLASH, List.of(
                minor(0, "Light Footwork I", "+1.5% Move Speed", "Shaves wasted weight from every step."),
                minor(1, "Zero-Cursed Step I", "+5% Dash Range", "Extends Phantom Flash reach slightly."),
                minor(2, "Quick Recovery I", "-3% Dash Cooldown", "Recovers dash footing faster."),
                minor(3, "Blade Grip I", "+1.5% Attack Speed", "Balances sudden stops into swift swings."),
                milestone(4, "Phantom Slipstream",
                        "Milestone: Dash Slow + Trail VFX",
                        "Dashing through enemies leaves a violet-obsidian slipstream trail, slows them briefly (1.5s), and scores a light graze."),
                minor(5, "Inverted Edge I", "+2% Armor Pierce", "Targets gaps in heavy plating."),
                minor(6, "Light Footwork II", "+1.5% Move Speed", "Glides smoothly between skirmishes."),
                minor(7, "Zero-Cursed Step II", "+6% Dash Range", "Lengthens burst reposition stride."),
                minor(8, "Quick Recovery II", "-4% Dash Cooldown", "Cycles Phantom Flash more briskly."),
                milestone(9, "Twin Shadow Stride",
                        "Milestone: 2 Dash Charges & 2 Air-Steps",
                        "Unlocks a second Phantom Flash charge and Air-Step with crisp violet afterimage bursts and shorter cooldown."),
                minor(10, "Predator Edge I", "+1.5% Attack Damage", "Follows dashes with decisive cuts."),
                minor(11, "Inverted Edge II", "+2.5% Armor Pierce", "Slices deeper past thick armor."),
                minor(12, "Light Footwork III", "+2% Move Speed", "Keeps pace with soaring foes."),
                minor(13, "Blade Grip II", "+2% Attack Speed", "Smooths aerial combo chains."),
                milestone(14, "Assassin's Opening",
                        "Milestone: Post-Dash Fang Flash",
                        "Within 2.5s after dashing, your next strike flares a violet fang arc (+15% armor pierce, modest bonus cut & chime)."),
                minor(15, "Zero-Cursed Step III", "+7% Dash Range", "Pushes burst stride across wide arenas."),
                minor(16, "Quick Recovery III", "-5% Dash Cooldown", "Minimizes downtime between flashes."),
                minor(17, "Inverted Edge III", "+2.5% Armor Pierce", "Carves reliably through boss guard."),
                minor(18, "Predator Edge II", "+2% Attack Damage", "Sharpens execution timing on openings."),
                capstone("Heavenly Flash",
                        "Ultimate: Peak Phantom Dash + Delayed Cut (42 Mana, 16s CD)",
                        "Peak Phantom Flash (2 Charges, 2 Air-Steps, 6.5b Range, -25% CD) with delayed spatial cuts (+35% power) on targets.")
        ));

        register(AnimeBranchId.HOLLOW_COLLAPSE, List.of(
                minor(0, "Six Eyes Reserve I", "+5 Max Mana", "Expands calm arcane storage."),
                minor(1, "Limitless Cycle I", "+3% Mana Regen", "Smooths ambient mana recovery."),
                minor(2, "Azure Focus I", "+2% Spell Power", "Tightens spatial compression in spells."),
                minor(3, "Spatial Cadence I", "-2% Skill Cooldown", "Shortens downtime between techniques."),
                milestone(4, "Mini Azure Pull",
                        "Milestone: 16% Gravity Tug Pulse",
                        "16% chance on hit (4s CD) spawns a compact Azure orb ring that gently tugs nearby mobs inward with a crystalline hum."),
                minor(5, "Six Eyes Reserve II", "+6 Max Mana", "Deepens capacity for heavy casts."),
                minor(6, "Limitless Cycle II", "+3.5% Mana Regen", "Stabilizes sustained spell flow."),
                minor(7, "Azure Focus II", "+2.5% Spell Power", "Strengthens pulling arcane pressure."),
                minor(8, "Crimson Haste I", "-2% Skill Cooldown", "Refreshes repulsive forces sooner."),
                milestone(9, "Infinite Circulation",
                        "Milestone: 12% Mana Echo Refund",
                        "After spending Mana on a skill, faint indigo motes swirl inward and refund 12% of that Mana 2s later."),
                minor(10, "Six Eyes Reserve III", "+7 Max Mana", "Supports back-to-back castings."),
                minor(11, "Limitless Cycle III", "+4% Mana Regen", "Accelerates between-volley recovery."),
                minor(12, "Azure Focus III", "+2.5% Spell Power", "Raises spell density across all elements."),
                minor(13, "Spatial Cadence II", "-2.5% Skill Cooldown", "Cuts recovery on signature abilities."),
                milestone(14, "Infinity Ripple",
                        "Milestone: Heavy-Hit Barrier (-22%)",
                        "Taking a heavy blow (12s CD) ripples a white-cyan Infinity barrier around you, dampening that hit by 22%."),
                minor(15, "Six Eyes Reserve IV", "+8 Max Mana", "Readies your pool for Singularity casts."),
                minor(16, "Limitless Cycle IV", "+4.5% Mana Regen", "Refills mana steadily during combat."),
                minor(17, "Azure Focus IV", "+3% Spell Power", "Hones peak spatial authority."),
                minor(18, "Crimson Haste II", "-2.5% Skill Cooldown", "Tightens rotation into seamless bursts."),
                capstone("Hollow Collapse",
                        "Ultimate: Convergent Hollow Purple (95 Mana, 30s CD)",
                        "Launch a non-blinding erasing singularity (+35% power) that drags enemies along its trajectory before detonating.")
        ));

        register(AnimeBranchId.GETSUGA_ECLIPSE, List.of(
                minor(0, "Spiritual Edge I", "+1.5% Attack Damage", "Steepens blade impact slightly."),
                minor(1, "Blade Tempo I", "+2% Attack Speed", "Smooths follow-through swings."),
                minor(2, "Lunar Bite I", "+2% Armor Pierce", "Thins enemy armor along the edge."),
                minor(3, "Bankai Stride I", "+1.5% Move Speed", "Tightens closing footwork."),
                milestone(4, "Mini Crescent Spark",
                        "Milestone: 16% Scarlet Slash Wave",
                        "16% chance on sword hit (3.5s CD) unleashes a thin scarlet-black crescent spark wave with low dmg and crisp slash SFX."),
                minor(5, "Spiritual Edge II", "+1.5% Attack Damage", "Adds weight to greatsword cleaves."),
                minor(6, "Blade Tempo II", "+2% Attack Speed", "Accelerates sweeping arcs."),
                minor(7, "Lunar Bite II", "+2.5% Armor Pierce", "Carves deeper against plated foes."),
                minor(8, "Eclipse Keen I", "+2% Crit Chance", "Catches openings mid-swing."),
                milestone(9, "Spiritual Execution",
                        "Milestone: Low-HP Pressure Ring",
                        "Hitting targets below 40% HP flares a dark-crimson pressure ring (+10% execution feel, modest bonus slash)."),
                minor(10, "Spiritual Edge III", "+2% Attack Damage", "Darkens blade aura with dense pressure."),
                minor(11, "Blade Tempo III", "+2.5% Attack Speed", "Chains fast eclipse combos."),
                minor(12, "Lunar Bite III", "+2.5% Armor Pierce", "Cuts cleanly past tough hides."),
                minor(13, "Bankai Stride II", "+2% Move Speed", "Closes distance effortlessly."),
                milestone(14, "Hollow Mask Surge",
                        "Milestone: Below 50% HP Mask Aura",
                        "Dropping below 50% HP (22s CD) ignites a 6s crimson mask swirl granting +10% Attack Damage and +10% Move Speed."),
                minor(15, "Spiritual Edge IV", "+2% Attack Damage", "Refines execution edge."),
                minor(16, "Eclipse Keen II", "+2.5% Crit Chance", "Raises critical consistency."),
                minor(17, "Lunar Bite IV", "+3% Armor Pierce", "Parts boss defenses smoothly."),
                minor(18, "Bankai Stride III", "+2% Move Speed", "Maintains relentless blade chase."),
                capstone("Getsuga Eclipse",
                        "Ultimate: Crimson-Black Crescent Wave (62 Mana, 21s CD)",
                        "Unleash a towering waning-moon crimson-black crescent (+35% power) that cleaves and withers all enemies ahead.")
        ));

        register(AnimeBranchId.SENBONZAKURA_BLOOM, List.of(
                minor(0, "Petal Tempo I", "+2% Attack Speed", "Lightens blade rhythm."),
                minor(1, "Graceful Step I", "+1.5% Move Speed", "Flows quietly around threats."),
                minor(2, "Blossom Pool I", "+5 Max Mana", "Stores calm spiritual energy."),
                minor(3, "Petal Edge I", "+2% Spell Power", "Refines drifting micro-blades."),
                milestone(4, "Petal Counter-Swirl",
                        "Milestone: 18% Sakura Retaliation",
                        "18% chance when hit (4s CD) scatters a soft pink sakura ring that pushes attackers back with gentle wind chimes."),
                minor(5, "Petal Tempo II", "+2% Attack Speed", "Links strikes into graceful flurries."),
                minor(6, "Scatter Flow I", "-2.5% Skill Cooldown", "Calls petals back slightly sooner."),
                minor(7, "Blossom Pool II", "+6 Max Mana", "Supports longer petal dances."),
                minor(8, "Petal Edge II", "+2% Spell Power", "Polishes blossom precision."),
                milestone(9, "Razor Petal Drift",
                        "Milestone: 15% Light Petal Bleed",
                        "15% chance on hit (3s CD) orbits 3 pink petals around the target, dealing light grazing bleed over 3s."),
                minor(10, "Petal Tempo III", "+2.5% Attack Speed", "Maintains rapid sweeping tempo."),
                minor(11, "Graceful Step II", "+2% Move Speed", "Glides across open halls."),
                minor(12, "Scatter Flow II", "-2.5% Skill Cooldown", "Shortens skill downtime."),
                minor(13, "Petal Keen I", "+2.5% Crit Chance", "Guides blades toward weak seams."),
                milestone(14, "Kageyoshi Encore",
                        "Milestone: Kill Petal Bloom (+6 Mana)",
                        "Defeating a foe (1.5s CD) bursts swirling sakura petals, restores 6 Mana, and adds +6% Attack Speed for 4s."),
                minor(15, "Petal Edge III", "+2.5% Spell Power", "Heightens petal storm output."),
                minor(16, "Blossom Pool III", "+6 Max Mana", "Extends continuous domain uptime."),
                minor(17, "Scatter Flow III", "-2.5% Skill Cooldown", "Swift petal reformation."),
                minor(18, "Petal Tempo IV", "+2.5% Attack Speed", "Peak blade poise before Kageyoshi."),
                capstone("Senbonzakura Bloom",
                        "Ultimate: Toggle Razor Petal Storm (55 Mana + 14/s)",
                        "Dissolve into a wide vortex of razor sakura petals (+35% power) that shreds nearby foes with rushing wind.")
        ));

        register(AnimeBranchId.RASENSHURIKEN_SPIRAL, List.of(
                minor(0, "Chakra Pool I", "+6 Max Mana", "Widens swirling chakra reserves."),
                minor(1, "Wind Spin I", "+2.5% Reaction Damage", "Boosts shearing wind reactions."),
                minor(2, "Sage Stride I", "+1.5% Move Speed", "Lightens footwork on rough terrain."),
                minor(3, "Spiral Focus I", "+2% Spell Power", "Tightens rotating chakra threads."),
                milestone(4, "Wind Spiral Puff",
                        "Milestone: 18% Gale Knock-Up",
                        "18% chance on hit (3.5s CD) bursts a crisp cyan wind spiral lifting the target slightly with a breezy snap."),
                minor(5, "Chakra Pool II", "+6 Max Mana", "Holds extra energy for reactions."),
                minor(6, "Wind Spin II", "+3% Reaction Damage", "Amplifies elemental detonations."),
                minor(7, "Sage Flow I", "+3% Mana Regen", "Draws ambient breeze into mana."),
                minor(8, "Spiral Edge I", "+2% Armor Pierce", "Micro-blades notch heavy armor."),
                milestone(9, "Sage Stillness",
                        "Milestone: Out-of-Combat Mana Surge",
                        "After 3s without taking damage, soft sage motes swirl around you and boost Mana regeneration by +35%."),
                minor(10, "Chakra Pool III", "+7 Max Mana", "Supports high-cost spiral casts."),
                minor(11, "Wind Spin III", "+3% Reaction Damage", "Sharpens elemental storm chaining."),
                minor(12, "Sage Stride II", "+2% Move Speed", "Weaves smoothly around bosses."),
                minor(13, "Spiral Focus II", "+2.5% Spell Power", "Elevates spell pressure."),
                milestone(14, "Cellular Vortex",
                        "Milestone: Crit Debuff Vortex",
                        "Critical hits (5s CD) pop a compact cyan vortex applying Slowness & Weakness (3s) and trimming 0.6s Ult CD."),
                minor(15, "Wind Spin IV", "+3.5% Reaction Damage", "Pushes wind-reaction synergy further."),
                minor(16, "Sage Flow II", "+3.5% Mana Regen", "Sustains relentless casting rhythm."),
                minor(17, "Spiral Edge II", "+2.5% Armor Pierce", "Cuts deeper into armored shells."),
                minor(18, "Chakra Pool IV", "+8 Max Mana", "Readies full-scale Rasenshuriken."),
                capstone("Rasenshuriken",
                        "Ultimate: Expanding Wind Vortex Dome (85 Mana, 28s CD)",
                        "Hurl a soaring wind-chakra shuriken (+35% power) that expands into a cellular-rending vortex dome.")
        ));

        register(AnimeBranchId.CHIDORI_RAIKIRI, List.of(
                minor(0, "Current Step I", "+1.5% Move Speed", "Quickens nerve impulses."),
                minor(1, "Piercing Spark I", "+2.5% Armor Pierce", "Focuses lightning at blade tips."),
                minor(2, "Sharingan Eye I", "+2% Crit Chance", "Reads early motion cues."),
                minor(3, "Voltage Tempo I", "+2% Attack Speed", "Overclocks quick skirmish swings."),
                milestone(4, "Static Chain Spark",
                        "Milestone: 16% Chain Lightning (1 Target)",
                        "16% chance on hit (3s CD) snaps a crisp cyan arc to 1 nearby foe (3b, low dmg, sharp electric crackle)."),
                minor(5, "Current Step II", "+1.5% Move Speed", "Keeps brisk flanking pace."),
                minor(6, "Piercing Spark II", "+2.5% Armor Pierce", "Punctures armor plating."),
                minor(7, "Sharingan Eye II", "+2% Crit Chance", "Tracks rapid feints cleanly."),
                minor(8, "Arc Recovery I", "-2% Skill Cooldown", "Recharges electric rhythm faster."),
                milestone(9, "Sharingan Evade",
                        "Milestone: 10% Lightning Dodge",
                        "While a Dash charge is ready (6s CD), 10% chance to sidestep a melee hit in a flash of bright cyan sparks."),
                minor(10, "Current Step III", "+2% Move Speed", "Darts cleanly across arenas."),
                minor(11, "Piercing Spark III", "+3% Armor Pierce", "Cuts cleanly past tough hides."),
                minor(12, "Sharingan Eye III", "+2.5% Crit Chance", "Sharpens vital-point precision."),
                minor(13, "Voltage Tempo II", "+2.5% Attack Speed", "Accelerates flurry strikes."),
                milestone(14, "Overload Chain II",
                        "Milestone: Dual Chain + Paralyze Pulse",
                        "Upgrades chain lightning to jump to 2 targets (4.5b) with crackling Slowness II paralyze (1.0s)."),
                minor(15, "Piercing Spark IV", "+3% Armor Pierce", "Readies armor-splitting thrusts."),
                minor(16, "Sharingan Eye IV", "+2.5% Crit Chance", "Locks onto openings reliably."),
                minor(17, "Voltage Tempo III", "+2.5% Attack Speed", "Sustains high-voltage pressure."),
                minor(18, "Arc Recovery II", "-2.5% Skill Cooldown", "Prepares rapid Raikiri follow-ups."),
                capstone("Chidori Raikiri",
                        "Ultimate: High-Voltage Lightning Surge (64 Mana, 21s CD)",
                        "Dash forward with a concentrated lightning lance (+35% power) that pierces targets and cracks shockwaves.")
        ));

        register(AnimeBranchId.SOLAR_JUDGMENT, List.of(
                minor(0, "Sun Breath I", "+1.5% Attack Damage", "Steadies breathing behind swings."),
                minor(1, "Solar Poise I", "+2% Attack Speed", "Keeps blade rhythm unbroken."),
                minor(2, "Clear Eye I", "+2% Crit Chance", "Spots slight openings early."),
                minor(3, "Ember Flow I", "+2.5% Reaction Damage", "Warms contact reactions gently."),
                milestone(4, "Sun-Arc Spark",
                        "Milestone: 16% Golden Slash Ring",
                        "16% chance on hit (3.5s CD) carves a crisp golden sun-arc ring with light solar dmg and steel chime."),
                minor(5, "Sun Breath II", "+1.5% Attack Damage", "Builds warm cutting power."),
                minor(6, "Clear Eye II", "+2% Crit Chance", "Deepens martial focus."),
                minor(7, "Dawn Step I", "+1.5% Move Speed", "Links stances while advancing."),
                minor(8, "Zenith Edge I", "+2.5% Armor Pierce", "Parts heavy guard cleanly."),
                milestone(9, "Solar Cadence",
                        "Milestone: Orbiting Cadence Motes",
                        "Landing hits within 2.2s builds up to 5 tiny golden orbiting motes (+2% Crit Chance per stack)."),
                minor(10, "Sun Breath III", "+2% Attack Damage", "Deepens flaming blade force."),
                minor(11, "Solar Poise II", "+2% Attack Speed", "Seamless form transitions."),
                minor(12, "Ember Flow II", "+3% Reaction Damage", "Fuels brighter elemental flares."),
                minor(13, "Clear Eye III", "+2.5% Crit Chance", "Sees vital muscle lines clearly."),
                milestone(14, "Radiant Cross-Cut",
                        "Milestone: Burning Foe Cross-Cut + Heal",
                        "Hitting a burning or debuffed foe (6s CD) flashes a gold X-cut, light dmg, and restores 1.0 HP."),
                minor(15, "Zenith Edge II", "+2.5% Armor Pierce", "Carves straight through shields."),
                minor(16, "Dawn Step II", "+2% Move Speed", "Advances effortlessly through fire."),
                minor(17, "Clear Eye IV", "+2.5% Crit Chance", "Approaches See-Through clarity."),
                minor(18, "Sun Breath IV", "+2% Attack Damage", "Final focus before Thirteenth Form."),
                capstone("Solar Judgment",
                        "Ultimate: Golden Dimensional Cut Lattice (74 Mana, 26s CD)",
                        "Draw and cleave space into a golden lattice (+35% power) of sustained radiant dimensional cuts.")
        ));

        register(AnimeBranchId.CONQUEROR_WRATH, List.of(
                minor(0, "Iron Resolve I", "+1.0 Max Health", "Anchors bodily durability."),
                minor(1, "Armament I", "+1.5% Attack Damage", "Hardens fists and blades slightly."),
                minor(2, "Firm Stance I", "+5% Knockback Resist", "Refuses to budge under pressure."),
                minor(3, "Piercing Will I", "+2% Armor Pierce", "Drives force inward past armor."),
                milestone(4, "Conqueror's Hush",
                        "Milestone: 16% Crimson Haki Pulse",
                        "16% chance on hit (4s CD) emits a dark-crimson pulse ring applying Weakness I (2.5s) with a deep bass thud."),
                minor(5, "Iron Resolve II", "+1.5 Max Health", "Thickens fighting endurance."),
                minor(6, "Armament II", "+2% Attack Damage", "Adds crushing momentum to blows."),
                minor(7, "Firm Stance II", "+5% Knockback Resist", "Absorbs heavy boss slams."),
                minor(8, "King's Eye I", "+2% Crit Chance", "Punishes flinching targets."),
                milestone(9, "Armament Burst",
                        "Milestone: Every 4th Hit Shock Puff",
                        "Every 4th melee hit bursts a black-crimson shock puff with modest knockback and sharp impact crack."),
                minor(10, "Iron Resolve III", "+1.5 Max Health", "Survives brutal close duels."),
                minor(11, "Armament III", "+2% Attack Damage", "Hardens every strike with dark sheen."),
                minor(12, "Piercing Will II", "+2.5% Armor Pierce", "Shakes foes beneath heavy mail."),
                minor(13, "Firm Stance III", "+5% Knockback Resist", "Unshakable against gusts and charges."),
                milestone(14, "Unbending Will",
                        "Milestone: Low-HP King's Roar (-20% DR)",
                        "Dropping below 35% HP (28s CD) blasts nearby foes back with crimson lightning and grants 20% DR for 4s."),
                minor(15, "Iron Resolve IV", "+2.0 Max Health", "Peak sovereign physical poise."),
                minor(16, "Armament IV", "+2% Attack Damage", "Delivers decisive heavy strikes."),
                minor(17, "Piercing Will III", "+2.5% Armor Pierce", "Splits defensive stances."),
                minor(18, "King's Eye II", "+2% Crit Chance", "Dominates prolonged boss clashes."),
                capstone("Conqueror's Wrath",
                        "Ultimate: Supreme King Shockwave (72 Mana, 26s CD)",
                        "Unleash a radial black-crimson Haki tempest (+35% power) that shatters footing and crushes surrounding foes.")
        ));

        register(AnimeBranchId.AZURE_LOTUS_DOMAIN, List.of(
                minor(0, "Dantian Qi I", "+6 Max Mana", "Nurtures a serene spiritual core."),
                minor(1, "Meridian Flow I", "+3.5% Mana Regen", "Circulates calm jade qi steadily."),
                minor(2, "Lotus Ward I", "+1.0 Max Health", "Tempers body with spirit vitality."),
                minor(3, "Array Rhythm I", "-2% Skill Cooldown", "Aligns floating sword patterns."),
                milestone(4, "Jade Qi Ripple",
                        "Milestone: Passive Qi & HP Ripple",
                        "Every 4.5s, a soft jade-azure lotus ripple restores +3 Mana and +0.5 HP with tranquil chime motes."),
                minor(5, "Dantian Qi II", "+6 Max Mana", "Deepens array endurance."),
                minor(6, "Meridian Flow II", "+4% Mana Regen", "Keeps mana topped during duels."),
                minor(7, "Sword Light I", "+2% Spell Power", "Polishes flying spirit blades."),
                minor(8, "Array Rhythm II", "-2% Skill Cooldown", "Smooths array transitions."),
                milestone(9, "Guardian Spirit Blade",
                        "Milestone: Counter-Strike Spirit Sword",
                        "When struck (4.5s CD), a single jade spirit-sword darts out to counter-poke the attacker with low dmg & chime."),
                minor(10, "Dantian Qi III", "+7 Max Mana", "Supports prolonged Domain uptime."),
                minor(11, "Meridian Flow III", "+4% Mana Regen", "Accelerates passive spirit recovery."),
                minor(12, "Lotus Ward II", "+1.5 Max Health", "Shields the meridian vessel."),
                minor(13, "Sword Light II", "+2.5% Spell Power", "Sharpens arrayed sword-light."),
                milestone(14, "Formation Harmony",
                        "Milestone: High-HP / Domain Resonance",
                        "While Domain is active or HP > 70%, faint jade runes orbit you (+10% Spell Power & -8% Skill Cooldown)."),
                minor(15, "Dantian Qi IV", "+8 Max Mana", "Prepares massive sword-array reserves."),
                minor(16, "Meridian Flow IV", "+4.5% Mana Regen", "Near-seamless spiritual cycling."),
                minor(17, "Sword Light III", "+2.5% Spell Power", "Elevates spirit-blade output."),
                minor(18, "Array Rhythm III", "-2.5% Skill Cooldown", "Prepares serene Domain control."),
                capstone("Azure Lotus Domain",
                        "Ultimate: Toggle Spirit Lotus Array (65 Mana + 15/s)",
                        "Unfurl a low-profile blooming lotus array launching 3-sword volleys (+35% power) across an 11b radius.")
        ));

        register(AnimeBranchId.EQUINOX_FURY_LOTUS, List.of(
                minor(0, "Flame Seed I", "+2.5% Reaction Damage", "Warms dual-flame resonance."),
                minor(1, "Alchemy Pool I", "+5 Max Mana", "Expands vessel for spirit fire."),
                minor(2, "Lotus Heat I", "+2% Spell Power", "Refines volatile flame output."),
                minor(3, "Ember Cycle I", "+2.5% Mana Regen", "Recycles spare heat into mana."),
                milestone(4, "Twin-Ember Seed",
                        "Milestone: 3-Hit Flame Blossom",
                        "Each melee hit stacks Ember Seed; every 3rd stack pops a small violet-amber blossom (modest dmg & soft crackle)."),
                minor(5, "Flame Seed II", "+3% Reaction Damage", "Deepens unstable fire combos."),
                minor(6, "Alchemy Pool II", "+6 Max Mana", "Carries extra essence per burst."),
                minor(7, "Lotus Heat II", "+2.5% Spell Power", "Intensifies twin-flame clarity."),
                minor(8, "Vent Cadence I", "-2% Skill Cooldown", "Releases heat buildup faster."),
                milestone(9, "Delayed Echo Ember",
                        "Milestone: Afterburn Echo Pop",
                        "Triggering your 3-hit blossom leaves a delayed violet-amber echo pop 1.0s later for extra feel & sparkle."),
                minor(10, "Flame Seed III", "+3% Reaction Damage", "Amplifies elemental detonations."),
                minor(11, "Ember Cycle II", "+3% Mana Regen", "Refills reserves from residual fire."),
                minor(12, "Lotus Heat III", "+2.5% Spell Power", "Raises heavenly fire density."),
                minor(13, "Alchemy Pool III", "+7 Max Mana", "Sustains cataclysm preparations."),
                milestone(14, "Soul Alchemy",
                        "Milestone: Burn-Kill Siphon (+8 Mana)",
                        "Slaying a burning enemy (2.5s CD) triggers a violet alchemy puff restoring 8 Mana and 1.5 HP."),
                minor(15, "Flame Seed IV", "+3.5% Reaction Damage", "Pushes fused fire reactions high."),
                minor(16, "Ember Cycle III", "+3% Mana Regen", "Steadies mana during long fights."),
                minor(17, "Lotus Heat IV", "+3% Spell Power", "Polishes cataclysm core."),
                minor(18, "Vent Cadence II", "-2.5% Skill Cooldown", "Shortens twin-flame cooldowns."),
                capstone("Equinox Fury Lotus",
                        "Ultimate: Twin-Flame Cataclysm (88 Mana, 29s CD)",
                        "Condense violet-amber flames into a spinning lotus (+35% power) that erupts in a sweeping dual detonation.")
        ));

        register(AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR, List.of(
                minor(0, "Immortal Marrow I", "+1.5 Max Health", "Tempers bones and blood."),
                minor(1, "Adamantine I", "+5% Knockback Resist", "Stands firm against gusts."),
                minor(2, "Golden Qi I", "+5 Max Mana", "Awakens steady golden reserve."),
                minor(3, "Vanguard Might I", "+1.5% Attack Damage", "Adds weight to sovereign strikes."),
                milestone(4, "Mini Bell Ripple",
                        "Milestone: 18% Golden Guard Ripple",
                        "18% chance when struck (4s CD) rings a soft golden bell ripple, dampening that blow by 12%."),
                minor(5, "Immortal Marrow II", "+1.5 Max Health", "Strengthens frontline endurance."),
                minor(6, "Adamantine II", "+5% Knockback Resist", "Anchors stance during sieges."),
                minor(7, "Astral Aura I", "+2% Spell Power", "Supports golden astral surges."),
                minor(8, "Golden Qi II", "+6 Max Mana", "Extends protective aura time."),
                milestone(9, "Golden Reflection",
                        "Milestone: Mild Melee Reflect (HP > 50%)",
                        "While above 50% HP, reflects 14% of melee hits (capped modest) with a crisp golden spark ring."),
                minor(10, "Immortal Marrow III", "+2.0 Max Health", "Deepens sovereign resilience."),
                minor(11, "Adamantine III", "+5% Knockback Resist", "Resists massive boss knockback."),
                minor(12, "Vanguard Might II", "+2% Attack Damage", "Drives heavy counterattacks."),
                minor(13, "Golden Qi III", "+6 Max Mana", "Fuels hybrid martial-arcane play."),
                milestone(14, "Astral Aegis",
                        "Milestone: Periodic Golden Ward (+1 Heart)",
                        "Every 20s, a soft temple chime manifests a shimmering golden ward (+2.0 Absorption for 7s)."),
                minor(15, "Immortal Marrow IV", "+2.0 Max Health", "Near-immortal base vitality."),
                minor(16, "Adamantine IV", "+5% Knockback Resist", "Immovable under heavy combos."),
                minor(17, "Astral Aura II", "+2% Spell Power", "Radiates sovereign golden qi."),
                minor(18, "Vanguard Might III", "+2% Attack Damage", "Prepares astral colossus power."),
                capstone("Sovereign Astral Avatar",
                        "Ultimate: Toggle Golden Bell Shield (60 Mana + 13/s)",
                        "Manifest the Golden Dharma Bell (65% DR, fire clear, retaliation shockwave +35% burst dmg).")
        ));
    }

    private SkillTreeCatalog() {}

    private static void register(AnimeBranchId branch, List<SkillNodeDef> nodes) {
        if (nodes.size() != NODES_PER_BRANCH) {
            throw new IllegalStateException("Branch " + branch + " must define exactly " + NODES_PER_BRANCH + " nodes");
        }
        // Assign sequential indices and default SP costs automatically to prevent drift
        SkillNodeDef[] indexed = new SkillNodeDef[NODES_PER_BRANCH];
        for (int i = 0; i < NODES_PER_BRANCH; i++) {
            SkillNodeDef raw = nodes.get(i);
            NodeKind kind = (i == CAPSTONE_NODE_INDEX) ? NodeKind.CAPSTONE
                    : (isMilestoneIndex(i) ? NodeKind.MILESTONE : NodeKind.MINOR);
            indexed[i] = new SkillNodeDef(i, raw.title(), raw.statSummary(), raw.detail(),
                    DEFAULT_COSTS[i], kind == NodeKind.CAPSTONE, kind);
        }
        CATALOG.put(branch, List.of(indexed));
    }

    private static SkillNodeDef minor(int index, String title, String statSummary, String detail) {
        return new SkillNodeDef(index, title, statSummary, detail, DEFAULT_COSTS[index], false, NodeKind.MINOR);
    }

    private static SkillNodeDef milestone(int index, String title, String statSummary, String detail) {
        return new SkillNodeDef(index, title, statSummary, detail, DEFAULT_COSTS[index], false, NodeKind.MILESTONE);
    }

    private static SkillNodeDef capstone(String title, String statSummary, String detail) {
        return new SkillNodeDef(CAPSTONE_NODE_INDEX, title, statSummary, detail,
                DEFAULT_COSTS[CAPSTONE_NODE_INDEX], true, NodeKind.CAPSTONE);
    }

    public static boolean isMilestoneIndex(int index) {
        return index == MILESTONE_1_INDEX || index == MILESTONE_2_INDEX || index == MILESTONE_3_INDEX;
    }

    /** Returns the 20 immutable node definitions for {@code branch}, or an empty list if null. */
    public static List<SkillNodeDef> nodesOf(AnimeBranchId branch) {
        if (branch == null) {
            return Collections.emptyList();
        }
        return CATALOG.getOrDefault(branch, Collections.emptyList());
    }

    /** Returns the node at {@code index} ({@code 0..19}) for {@code branch}, or {@code null} if invalid. */
    public static SkillNodeDef nodeOf(AnimeBranchId branch, int index) {
        if (branch == null || index < 0 || index >= NODES_PER_BRANCH) {
            return null;
        }
        List<SkillNodeDef> list = CATALOG.get(branch);
        return list != null && index < list.size() ? list.get(index) : null;
    }

    /** Returns total Skill Points required to unlock all 20 nodes on {@code branch} (44 SP). */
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
