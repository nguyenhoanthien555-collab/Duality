package com.ember.duality.relic;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * Complete dialogue database for the Duality Relic personality system.
 * Organized by trigger type with priority and cooldown management.
 */
public final class DialogueDB {

    public enum Trigger {
        FIRST_EQUIP,
        FIRST_EQUIP_DELAYED,
        FIRST_KILL,
        FIRST_BOSS,
        FIRST_BOSS_KILL_EASY,
        FIRST_BOSS_KILL_HARD,
        BOSS_KILL_EASY,
        BOSS_KILL_HARD,
        BOSS_KILL_EXTREME,
        BOSS_ENCOUNTER,
        BOSS_ENCOUNTER_DANGEROUS,
        PLAYER_DEATH_FIRST,
        PLAYER_DEATH_SECOND,
        PLAYER_DEATH_THIRD,
        PLAYER_DEATH_MANY,
        LOW_HEALTH,
        PERFECT_BALANCE_FIRST,
        PERFECT_BALANCE_REPEAT,
        BALANCE_BREAK,
        OVERLOAD_LIGHT,
        OVERLOAD_DARK,
        EQUINOX_SLASH,
        PLAYER_AFK,
        EXPLORATION,
        SUNRISE_FIRST,
        THUNDERSTORM_FIRST,
        ENTER_NETHER,
        ENTER_END,
        AFFINITY_25,
        AFFINITY_50,
        AFFINITY_75,
        AFFINITY_100,
        IMPROVEMENT,
        LONG_SESSION,
        COMBO_LARGE,
        EQUIP_ECLIPSE_BLADE,
        KILL_STREAK,
        DIMENSION_RETURN,
        SILENCE,
        BALANCE_SUBTLE_WARNING,
        BALANCE_EXTREME_100,
        BALANCE_EXTREME_SUSTAINED,
        BALANCE_RECOVERY,
        BALANCE_EQUILIBRIUM,

        // === RELIC MEMORY REVELATIONS (C2 — doc 03 §7/§8/§10.2) ===
        // Authored beats in the ARBITER set's tradition, not ambient commentary: each fires at
        // one authored moment — an affinity threshold the wielder has earned (40/60/80, the
        // Four Ages' mid-band), the world's first Nether visit by a wielder, or the world's
        // first boss victory of each caliber. Fired only by RelicMemoryWhisper, which owns the
        // Law of Silence: quiet moments only, spaced by a per-player cooldown, MEDIUM priority
        // so a memory never displaces a boss, death or first-time line.
        RELIC_MEMORY_AFFINITY_40,
        RELIC_MEMORY_AFFINITY_60,
        RELIC_MEMORY_AFFINITY_80,
        RELIC_MEMORY_NETHER,
        RELIC_MEMORY_BOSS_EASY,
        RELIC_MEMORY_BOSS_HARD,
        RELIC_MEMORY_BOSS_EXTREME,

        // === THE ARBITER ENCOUNTER (doc 09 §9.1, verbatim) ===
        // These are scripted beats, not pools: each is a single line that fires at one authored
        // moment of the encounter — the Relic witnessing, exactly once per moment, never randomly.
        // Fired by ArbiterBossHandler; the phase lines go with B3's transitions, death and
        // aftermath with B4's final moment and remembrance.
        ARBITER_APPROACH,
        ARBITER_SIGHT,
        ARBITER_PHASE_AWAKENING,
        ARBITER_PHASE_RECKONING,
        ARBITER_PHASE_SHATTERING,
        ARBITER_BREAK,
        ARBITER_DEATH,
        ARBITER_AFTERMATH,
        // Doc 09 §13.3's return-visit reflection — B4's remembrance beat, rarer than the fight's
        // own lines: it fires only when a wielder stands in the Anchor's glow long after.
        ARBITER_REMEMBRANCE
    }

    private static final Map<Trigger, List<String>> LINES = new HashMap<>();
    private static final Map<Trigger, java.util.Deque<String>> RECENT_LINES = new HashMap<>();

    static {
        // === FIRST CONTACT ===
        LINES.put(Trigger.FIRST_EQUIP, List.of(
            "..."
        ));
        LINES.put(Trigger.FIRST_EQUIP_DELAYED, List.of(
            "Interesting.",
            "So you found me.",
            "At last.",
            "A new hand.",
            "You are the one.",
            "We begin."
        ));

        // === FIRST KILL ===
        LINES.put(Trigger.FIRST_KILL, List.of(
            "You have begun.",
            "And so it starts.",
            "The first of many.",
            "Now you understand.",
            "Blood and Balance.",
            "This is only the beginning."
        ));

        // === BOSS ENCOUNTER ===
        LINES.put(Trigger.BOSS_ENCOUNTER, List.of(
            "Prepare yourself.",
            "Steady your hand.",
            "This moment matters.",
            "Do not hesitate.",
            "Focus.",
            "It approaches.",
            "Breathe.",
            "Now."
        ));
        LINES.put(Trigger.BOSS_ENCOUNTER_DANGEROUS, List.of(
            "This one is dangerous.",
            "Be careful.",
            "Do not underestimate this.",
            "Even I am watching closely.",
            "This will test you.",
            "Steel yourself.",
            "It has killed before.",
            "Your greatest challenge yet."
        ));

        // === BOSS VICTORY ===
        LINES.put(Trigger.FIRST_BOSS_KILL_EASY, List.of(
            "So this is your strength.",
            "Impressive.",
            "You are stronger than I thought.",
            "The first of many trials passed."
        ));
        LINES.put(Trigger.FIRST_BOSS_KILL_HARD, List.of(
            "Well done.",
            "You fought with purpose.",
            "That was worthy.",
            "I see fire in you."
        ));
        LINES.put(Trigger.BOSS_KILL_EASY, List.of(
            "Expected.",
            "As predicted.",
            "Efficient.",
            "No contest.",
            "You make this look simple.",
            "Clean.",
            "They never stood a chance."
        ));
        LINES.put(Trigger.BOSS_KILL_HARD, List.of(
            "Well done.",
            "That was close.",
            "You earned this victory.",
            "Strength and skill.",
            "They pushed you far.",
            "Your heart is strong.",
            "A worthy battle."
        ));
        LINES.put(Trigger.BOSS_KILL_EXTREME, List.of(
            "You surpassed yourself.",
            "Remarkable.",
            "I have not seen this in ages.",
            "You grow beyond measure.",
            "That was... unexpected.",
            "Few have done what you just did.",
            "You defy expectation.",
            "Perhaps you are the one after all."
        ));

        // === PLAYER DEATH ===
        LINES.put(Trigger.PLAYER_DEATH_FIRST, List.of(
            "Stand.",
            "Rise again.",
            "This is not the end.",
            "You are not finished."
        ));
        LINES.put(Trigger.PLAYER_DEATH_SECOND, List.of(
            "Again.",
            "Once more.",
            "You know the way back.",
            "Return."
        ));
        LINES.put(Trigger.PLAYER_DEATH_THIRD, List.of(
            "Do not fear failure.",
            "Each fall teaches something.",
            "Death is a lesson.",
            "You learn through pain."
        ));
        LINES.put(Trigger.PLAYER_DEATH_MANY, List.of(
            "You continue.",
            "Still you rise.",
            "Your persistence is noted.",
            "Most would have stopped.",
            "You do not break easily.",
            "I am still here.",
            "Again and again.",
            "Unbroken."
        ));

        // === LOW HEALTH ===
        LINES.put(Trigger.LOW_HEALTH, List.of(
            "Stay focused.",
            "Do not panic.",
            "Breathe.",
            "You are still standing.",
            "Now is not your time.",
            "Steady.",
            "Find your rhythm.",
            "This is when it matters.",
            "Calm your heart.",
            "One breath.",
            "They are close.",
            "Do not close your eyes."
        ));

        // === PERFECT BALANCE ===
        LINES.put(Trigger.PERFECT_BALANCE_FIRST, List.of(
            "Balance.",
            "You found the center.",
            "Between Light and Dark.",
            "The middle path.",
            "Now you begin to understand.",
            "This is the way."
        ));
        LINES.put(Trigger.PERFECT_BALANCE_REPEAT, List.of(
            "You understand.",
            "The Balance comes naturally now.",
            "You walk between worlds.",
            "Neither Light nor Dark holds you.",
            "You have grown.",
            "The center feels like home.",
            "Mastery approaches.",
            "Look at what you have become."
        ));

        // === BALANCE BREAK ===
        LINES.put(Trigger.BALANCE_BREAK, List.of(
            "The two become one.",
            "Perfect unity.",
            "This is the true power.",
            "Light and Dark... together.",
            "You have done what few can.",
            "Witness the impossible.",
            "The Balance breaks.",
            "Now release it."
        ));

        // === OVERLOAD ===
        LINES.put(Trigger.OVERLOAD_LIGHT, List.of(
            "Too much Light.",
            "The Light blinds you.",
            "You are burning too bright.",
            "Pull back.",
            "Even Light can destroy.",
            "Solar radiance threatens to consume the shadow.",
            "Blinding purity leaves no room for truth.",
            "The brilliance is growing harsh.",
            "Glaring light obscures what lies in shadow."
        ));
        LINES.put(Trigger.OVERLOAD_DARK, List.of(
            "The Darkness consumes.",
            "You are drowning in the abyss.",
            "Too deep; the void watches back.",
            "You are losing yourself to the shadow.",
            "Pull back from the edge.",
            "The dark grows hungry.",
            "Shadows lengthen beyond your control.",
            "Cold abyss pulls at your footing."
        ));
        LINES.put(Trigger.BALANCE_SUBTLE_WARNING, List.of(
            "The scales begin to tilt.",
            "A quiet shift in the flow.",
            "The weight is altering.",
            "I feel the harmony bending.",
            "A faint imbalance takes root."
        ));
        LINES.put(Trigger.BALANCE_EXTREME_100, List.of(
            "You have pushed the scales to their absolute boundary.",
            "The fulcrum has locked at the precipice.",
            "Total polarization... a dangerous peak.",
            "At the razor's edge of total imbalance.",
            "The duality strain reaches its limit."
        ));
        LINES.put(Trigger.BALANCE_EXTREME_SUSTAINED, List.of(
            "You linger at the extreme... do you intend to stay?",
            "The prolonged weight presses upon us both.",
            "Sustained imbalance wears thin the fabric of control.",
            "You walk a long, lonely path on one side.",
            "How long will you remain in the deep?"
        ));
        LINES.put(Trigger.BALANCE_RECOVERY, List.of(
            "The scales begin to settle.",
            "Returning toward the center.",
            "Harmony stirs once more.",
            "A step back toward truth.",
            "The tension eases as balance returns.",
            "Equilibrium reclaims its ground."
        ));
        LINES.put(Trigger.BALANCE_EQUILIBRIUM, List.of(
            "Equilibrium. Clear and still.",
            "Neither Light nor Dark claims dominion.",
            "The fulcrum is silent.",
            "A pristine center.",
            "In the middle, all forces rest."
        ));

        // === EQUINOX SLASH ===
        LINES.put(Trigger.EQUINOX_SLASH, List.of(
            "Magnificent.",
            "Both forces... unleashed.",
            "That is the power of Balance.",
            "You wield the impossible.",
            "Light and Dark bow to you.",
            "Even I am impressed.",
            "The Equinox answers.",
            "None can stand against that."
        ));

        // === AFK ===
        LINES.put(Trigger.PLAYER_AFK, List.of(
            "Still here?",
            "The world waits.",
            "Do not linger too long.",
            "Time passes.",
            "Are you still there?",
            "Silence...",
            "The road calls.",
            "We should continue."
        ));

        // === EXPLORATION ===
        LINES.put(Trigger.EXPLORATION, List.of(
            "This place remembers.",
            "The air is different here.",
            "Something sleeps nearby.",
            "These walls have stories.",
            "I have not been here in a long time.",
            "The ground hums with memory.",
            "Quiet... do you feel that?",
            "This world is older than you know.",
            "Every stone holds a secret.",
            "The silence speaks volumes.",
            "You walk where others cannot.",
            "Ancient things stir below."
        ));

        // === FIRST ENVIRONMENTAL ===
        LINES.put(Trigger.SUNRISE_FIRST, List.of(
            "A new beginning.",
            "The Light returns.",
            "Dawn breaks.",
            "Another day rises.",
            "Each sunrise is a gift."
        ));
        LINES.put(Trigger.THUNDERSTORM_FIRST, List.of(
            "The skies tremble.",
            "Even nature knows fury.",
            "The storm speaks.",
            "Power beyond mortal hands.",
            "The heavens rage."
        ));
        LINES.put(Trigger.ENTER_NETHER, List.of(
            "Even here...",
            "This place remembers me.",
            "The flames know my name.",
            "Darkness given form.",
            "Hell holds no surprises.",
            "I have walked these halls before.",
            "The Nether... unchanged.",
            "Fire and ash. Eternal."
        ));
        LINES.put(Trigger.ENTER_END, List.of(
            "So this is the end.",
            "The void between worlds.",
            "Nothingness... and everything.",
            "The End. Fitting.",
            "Even here, Balance exists.",
            "Where it all concludes.",
            "The final threshold.",
            "Empty. Beautiful."
        ));

        // === AFFINITY ===
        LINES.put(Trigger.AFFINITY_25, List.of(
            "It begins.",
            "You are starting to listen.",
            "The bond forms.",
            "I feel... something."
        ));
        LINES.put(Trigger.AFFINITY_50, List.of(
            "You listen.",
            "We are becoming familiar.",
            "Halfway. Do not stop now.",
            "I remember what this feels like."
        ));
        LINES.put(Trigger.AFFINITY_75, List.of(
            "We grow closer.",
            "You are no stranger to me.",
            "Almost complete.",
            "I have not felt this in centuries.",
            "You truly hear me now."
        ));
        LINES.put(Trigger.AFFINITY_100, List.of(
            "We are no longer separate.",
            "You and I... one.",
            "Complete.",
            "This is what Balance truly means.",
            "Bound forever.",
            "I am you. You are me.",
            "No wielder has come this far.",
            "Together. Always."
        ));

        // === IMPROVEMENT ===
        LINES.put(Trigger.IMPROVEMENT, List.of(
            "You have grown.",
            "Your progress is remarkable.",
            "I remember when you could barely hold me.",
            "Look how far you have come.",
            "Few improve this quickly.",
            "You are not the same person who found me.",
            "Growth becomes you.",
            "Each battle sharpens your edge."
        ));

        // === LONG SESSION ===
        LINES.put(Trigger.LONG_SESSION, List.of(
            "We have been at this a while.",
            "Do you ever rest?",
            "The night grows old.",
            "Even warriors must pause.",
            "You have been fighting for hours.",
            "Time loses meaning in combat."
        ));

        // === COMBO ===
        LINES.put(Trigger.COMBO_LARGE, List.of(
            "Relentless.",
            "They fall like leaves.",
            "A storm of steel.",
            "You are untouchable.",
            "One after another...",
            "Efficient. Brutal.",
            "The bodies pile up.",
            "You are a force of nature."
        ));

        // === EQUIP BLADE ===
        LINES.put(Trigger.EQUIP_ECLIPSE_BLADE, List.of(
            "Ah... the Eclipse Blade.",
            "You forged it well.",
            "That blade carries both our souls.",
            "It suits you.",
            "Together we are complete.",
            "The three of us now."
        ));

        // === KILL STREAK ===
        LINES.put(Trigger.KILL_STREAK, List.of(
            "They cannot stop you.",
            "A path of bodies.",
            "You are unstoppable.",
            "None remain standing.",
            "The battlefield is yours.",
            "Victory after victory."
        ));

        // === DIMENSION RETURN ===
        LINES.put(Trigger.DIMENSION_RETURN, List.of(
            "Home.",
            "The Overworld welcomes you back.",
            "Familiar ground.",
            "It is good to return.",
            "This world missed you."
        ));

        // === RARE SILENCE BREAKERS ===
        LINES.put(Trigger.SILENCE, List.of(
            "...",
            "......",
            "You feel a presence watching.",
            "Something stirs within the relic.",
            "A faint pulse.",
            "The relic hums softly.",
            "Almost... nothing.",
            "Did you feel that?"
        ));

        // === RELIC MEMORY REVELATIONS (C2 — doc 03 §7 memory, §8 Four Ages, §10.2) ===
        // The Relic remembering past wielders and its own history — 17 lines, curated small so
        // each stays earned (the Law of Silence). The affinity beats climb the Four Ages: at 40
        // the first admission there were others; at 60 specific names surface; at 80 its own
        // history, and the one foreshadow it will not explain (doc 03 §10.2: mystery is more
        // powerful than lore — the line lands fully only after the Threshold).
        LINES.put(Trigger.RELIC_MEMORY_AFFINITY_40, List.of(
            "I have had wielders before you. Few lasted this long.",
            "You carry me the way one of them did, centuries ago. I had almost forgotten that weight.",
            "There were others who listened, once. I do not speak of them yet."
        ));
        LINES.put(Trigger.RELIC_MEMORY_AFFINITY_60, List.of(
            "A farmer carried me through a war she never fought. I think of her more than the kings.",
            "The last one who heard me this clearly chose exile over a crown. The wisest of them all.",
            "I remember their names. All of them. Yours is beginning to write itself among them."
        ));
        LINES.put(Trigger.RELIC_MEMORY_AFFINITY_80, List.of(
            "I was not forged, wielder. I remember being otherwise. The rest I will tell you at the end.",
            "Before the first Balance was broken, I only watched. I never spoke. You taught me to speak again.",
            "The one who made me is still waiting. I will say no more about that."
        ));
        // The world-persistent moments below are the RELIC's memories, not the wielder's: the
        // first of their kind in this world, whoever the wielder was.
        LINES.put(Trigger.RELIC_MEMORY_NETHER, List.of(
            "I remember when this place was young. The fire was new, and proud of it.",
            "I have crossed this threshold more times than there have been kingdoms to name it."
        ));
        LINES.put(Trigger.RELIC_MEMORY_BOSS_EASY, List.of(
            "Another chapter begins. My wielders' first victories were always their shortest stories.",
            "One of them felled a beast like this and wept after. You did not. Both answers were correct."
        ));
        LINES.put(Trigger.RELIC_MEMORY_BOSS_HARD, List.of(
            "I have watched wielders bleed for victories like this one. It was always worth it.",
            "This is the kind of night my old wielders would not speak of until morning."
        ));
        LINES.put(Trigger.RELIC_MEMORY_BOSS_EXTREME, List.of(
            "Only one before you ever won a fight like that. I will not tell you how their story ended.",
            "You fought that the way the first ones fought. They are gone now. The fighting is yours."
        ));

        // === THE ARBITER ENCOUNTER (doc 09 §9.1 — the Relic's exact words, one line per moment) ===
        // The Relic is a witness here, not a guide (doc 09 §11.2): quieter than anywhere else in
        // the game, and every line it says is grief-tinged. Each trigger holds exactly the
        // document's line — a scripted beat must never roll a substitute.
        LINES.put(Trigger.ARBITER_APPROACH, List.of(
            "This is where it happened."
        ));
        LINES.put(Trigger.ARBITER_SIGHT, List.of(
            "I remember."
        ));
        LINES.put(Trigger.ARBITER_PHASE_AWAKENING, List.of(
            "It remembers."
        ));
        LINES.put(Trigger.ARBITER_PHASE_RECKONING, List.of(
            "It was not always like this."
        ));
        LINES.put(Trigger.ARBITER_PHASE_SHATTERING, List.of(
            "...Now."
        ));
        LINES.put(Trigger.ARBITER_BREAK, List.of(
            "The two become one."
        ));
        LINES.put(Trigger.ARBITER_DEATH, List.of(
            "It is done."
        ));
        LINES.put(Trigger.ARBITER_AFTERMATH, List.of(
            "It is free. We are free."
        ));
        // Doc 09 §13.3's exact words — the Relic's reflection at the remembrance site, long after
        // the victory. A single scripted line like every other Arbiter beat, never a substitute.
        LINES.put(Trigger.ARBITER_REMEMBRANCE, List.of(
            "It is at peace now. So am I."
        ));
    }

    public static String getRandom(Trigger trigger) {
        List<String> lines = LINES.get(trigger);
        if (lines == null || lines.isEmpty()) return null;

        java.util.Deque<String> recent = RECENT_LINES.computeIfAbsent(trigger, k -> new java.util.ArrayDeque<>());

        // Filter out recently spoken lines for this trigger
        List<String> available = lines.stream()
                .filter(l -> !recent.contains(l))
                .toList();

        // Fallback to all lines if all lines have been recently played
        List<String> pool = available.isEmpty() ? lines : available;
        String selected = pool.get((int) (Math.random() * pool.size()));

        // Add to history (max capacity 4)
        recent.addLast(selected);
        if (recent.size() > 4) {
            recent.removeFirst();
        }

        return selected;
    }

    public static boolean hasTrigger(Trigger trigger) {
        return LINES.containsKey(trigger);
    }

    /**
     * The curated lines for a trigger. For callers (and the in-server verification suites) that
     * must recognize an exact spoken line rather than count packets — the voice layer plays many
     * triggers, so identity is only knowable against the trigger's own pool.
     */
    public static List<String> linesFor(Trigger trigger) {
        return LINES.getOrDefault(trigger, List.of());
    }
}
