package com.ember.duality;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.ember.duality.WeaponSpriteCanvas.palette;
import static com.ember.duality.WeaponSpriteCanvas.rgb;
import static com.ember.duality.WeaponSpriteCanvas.rgba;
import static com.ember.duality.WeaponSpriteCanvas.shift;
import static com.ember.duality.WeaponSpriteCanvas.writeStrip;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Final asset pass for the faction weapons.
 *
 * <p>The normal item model path is intentionally kept vanilla-friendly: a detailed, animated 32px sprite
 * gives both the inventory and held model the same recognisable silhouette without a custom renderer. Each
 * sprite has a structural motif which stays stable between animation frames; only contained energy moves.
 */
final class FactionVisualAssetGenerator {

    private static final Map<Character, Color> LIGHT = palette(
            'K', rgb(0x11101b), 'D', rgb(0x493a31), 'B', rgb(0xdde7ed), 'I', rgb(0xfff3cc),
            'G', rgb(0xc99a3c), 'A', rgb(0x4ba8bd), 'E', rgb(0xffe47a), 'S', rgba(0xffffff, 238));
    private static final Map<Character, Color> DARK = palette(
            'K', rgb(0x08050f), 'D', rgb(0x21162f), 'B', rgb(0x433254), 'I', rgb(0x8c789e),
            'G', rgb(0x9f7745), 'A', rgb(0x6d3fc2), 'E', rgb(0xcf8aff), 'S', rgba(0xf0dcff, 238));
    private static final Map<Character, Color> BALANCE = palette(
            'K', rgb(0x0d1219), 'D', rgb(0x30353c), 'B', rgb(0x7d8b96), 'I', rgb(0xdbe4e8),
            'G', rgb(0xc6a866), 'A', rgb(0x4b9cc1), 'E', rgb(0xee6a3a), 'S', rgba(0xf8ffff, 238));
    private static final Map<Character, Color> ECLIPSE = palette(
            'K', rgb(0x090711), 'D', rgb(0x29213b), 'B', rgb(0x796e96), 'I', rgb(0xf0e9ff),
            'G', rgb(0xc89f4e), 'A', rgb(0x7656d8), 'E', rgb(0xffdc72), 'S', rgba(0xffffff, 245));

    private FactionVisualAssetGenerator() {
    }

    static File write(String name) {
        return switch (name) {
            case "leviathan_fang" -> write(name, leviathan(), LIGHT, 4, true, 4);
            case "stormchain" -> write(name, stormchain(), LIGHT, 3, false, 4);
            case "thunderheart" -> write(name, thunderheart(), LIGHT, 3, true, 4);
            case "astral_fang" -> write(name, astral(), LIGHT, 4, true, 4);
            case "umbral_edge" -> write(name, umbral(), DARK, 4, true, 4);
            case "soulreaper" -> write(name, soulreaper(), DARK, 4, true, 4);
            case "abyssal_cleaver" -> write(name, cleaver(), DARK, 4, false, 4);
            case "voidforged_aegis" -> write(name, aegis(), BALANCE, 4, true, 4);
            case "everguard" -> write(name, everguard(), BALANCE, 4, true, 4);
            case "bloodfire_reaver" -> write(name, bloodfire(), BALANCE, 3, true, 4);
            default -> throw new IllegalArgumentException("No final faction art registered for " + name);
        };
    }

    static File writeGodslayer(String name, int stage) {
        WeaponSpriteCanvas base = godslayer(stage);
        List<WeaponSpriteCanvas> frames = shimmer(base, new int[][]{{27, 4}, {23, 9}, {18, 14}, {13, 19}},
                stage >= 4 ? 1 : 0, stage >= 5 ? 2 : 1);
        return writeStrip(name, frames, mythPalette(stage), stage >= 5 ? 2 : 4, true);
    }

    static void writeEndgame() {
        write("eclipse_blade", eclipse(), ECLIPSE, 3, true, 4);
        writeBow("aethernox_bow", bow(0));
        writeBow("aethernox_bow_pulling_0", bow(1));
        writeBow("aethernox_bow_pulling_1", bow(2));
        writeBow("aethernox_bow_pulling_2", bow(3));
        write("stormchain_overload", stormchainOverload(), LIGHT, 2, false, 4);
        write("thunderheart_armed", thunderheartArmed(), LIGHT, 2, true, 4);
    }

    private static File write(String name, WeaponSpriteCanvas base, Map<Character, Color> palette,
                              int frametime, boolean smooth, int frames) {
        List<WeaponSpriteCanvas> art = shimmer(base, new int[][]{{27, 4}, {22, 9}, {17, 14}, {12, 19}}, 1, 1);
        List<Map<Character, Color>> palettes = pulse(palette, frames);
        File out = writeStrip(name, art, palettes, frametime, smooth);
        assertTrue(out.exists() && out.length() > 0, name + " was not written");
        return out;
    }

    /** Bow frames pulse by colour only. Moving a sparkle would break its deliberate horizontal aim symmetry. */
    private static File writeBow(String name, WeaponSpriteCanvas base) {
        return writeStrip(name, WeaponSpriteCanvas.still(base, 4), pulse(ECLIPSE, 4), 3, true);
    }

    private static List<Map<Character, Color>> pulse(Map<Character, Color> base, int frames) {
        List<Map<Character, Color>> result = new ArrayList<>();
        int[] glow = {0xffd765, 0xffffff, 0xb87bff, 0xffa44f};
        for (int i = 0; i < frames; i++) {
            result.add(shift(base, 'S', rgba(glow[i % glow.length], i == 1 ? 255 : 220),
                    'E', rgb(glow[i % glow.length])));
        }
        return result;
    }

    private static List<WeaponSpriteCanvas> shimmer(WeaponSpriteCanvas base, int[][] positions,
                                                      int arm, int trailArm) {
        List<WeaponSpriteCanvas> result = new ArrayList<>();
        for (int i = 0; i < positions.length; i++) {
            WeaponSpriteCanvas frame = base.copy();
            frame.spark(positions[i][0], positions[i][1], arm, 'S');
            int[] tail = positions[(i + 2) % positions.length];
            frame.spark(tail[0], tail[1], trailArm - 1, 'E');
            result.add(frame);
        }
        return result;
    }

    // A hooked fossil fang, not a sword: bone jaw, tidal fins, engraved celestial nodes.
    private static WeaponSpriteCanvas leviathan() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();
        c.bar(5, 28, 10, 22, 4, 'D'); c.diamond(4, 29, 2.2, 'G');
        c.polygon(new double[][]{{10,22},{5,19},{8,25}}, 'A'); c.polygon(new double[][]{{12,21},{18,23},{14,25}}, 'A');
        c.spine(new double[][]{{11,21},{14,16},{18,11},{23,7},{28,5}}, new double[]{7,7,6,4,1}, 'B');
        c.spine(new double[][]{{11,19},{14,15},{18,10},{23,6},{28,4}}, new double[]{2,2,2,1,0.5}, 'I');
        c.discClear(17,17,1.6); c.discClear(21,12,1.4); c.discClear(24,8,1.1);
        c.diamond(14,17,1.1,'E'); c.diamond(19,11,1.0,'E'); c.diamond(24,7,0.9,'E'); c.outline(); return c;
    }

    // Four hollow conductive links and an overload crystal make the mechanic legible without particles.
    private static WeaponSpriteCanvas stormchain() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();
        c.bar(5,28,9,23,4,'D'); c.diamond(4,29,2,'G');
        c.ring(11,20,3.3,1.7,'G'); c.ring(15,16,3.3,1.7,'B'); c.ring(19,12,3.3,1.7,'G'); c.ring(22,9,3.1,1.7,'B');
        c.diamond(26,5,5.2,'A'); c.diamond(26,5,3.2,'E');
        for (int i=0;i<6;i++) { double a=Math.PI*2*i/6; c.polygon(new double[][]{{26+Math.cos(a)*8,5+Math.sin(a)*8},{26+Math.cos(a+.28)*4,5+Math.sin(a+.28)*4},{26+Math.cos(a-.28)*4,5+Math.sin(a-.28)*4}},'I'); }
        c.outline(); return c;
    }

    // Orb in a containment gyroscope: it intentionally reads as a core relic before it reads as a weapon.
    private static WeaponSpriteCanvas thunderheart() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();
        c.bar(6,29,14,19,3.5,'D'); c.diamond(5,30,2,'G');
        c.ring(20,10,9,2.0,'G'); c.ring(20,10,6.4,1.4,'A');
        c.box(20,10,45,10.5,1.4,'B'); c.box(20,10,-45,10.5,1.4,'B');
        c.disc(20,10,4.3,'A'); c.disc(20,10,3.0,'E'); c.diamond(20,10,2.0,'S');
        c.bar(14,19,17,15,3,'G'); c.outline(); return c;
    }

    /** Full charge uses extra containment rings and exposed arcs, not merely a brighter base texture. */
    private static WeaponSpriteCanvas stormchainOverload() {
        WeaponSpriteCanvas c = stormchain();
        c.ring(11,20,4.7,0.8,'E'); c.ring(15,16,4.7,0.8,'E'); c.ring(19,12,4.7,0.8,'E');
        c.spark(23,9,2,'S'); c.spark(26,5,2,'S'); return c;
    }

    /** Armed Thunderheart gains an outer gyro and a compressed white core. */
    private static WeaponSpriteCanvas thunderheartArmed() {
        WeaponSpriteCanvas c = thunderheart();
        c.ring(20,10,11,0.9,'E'); c.ring(20,10,5.0,1.0,'S'); c.spark(20,10,2,'S'); return c;
    }

    // Ivory talon with five individually visible illuminated rune sockets.
    private static WeaponSpriteCanvas astral() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();
        c.bar(5,28,10,22,3.4,'D'); c.diamond(4,29,2,'G');
        c.spine(new double[][]{{10,22},{14,18},{18,13},{23,9},{29,6}}, new double[]{4.5,4,3,2,0.8},'B');
        c.spine(new double[][]{{10,21},{14,17},{18,12},{23,8},{29,5}}, new double[]{1.6,1.5,1.3,1,0.4},'I');
        for (int i=0;i<5;i++) c.diamond(13+i*3,18-i*2.7,0.75,'E');
        c.polygon(new double[][]{{9,22},{5,20},{7,24}},'G'); c.outline(); return c;
    }

    private static WeaponSpriteCanvas umbral() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();
        c.bar(5,28,11,22,3.6,'D'); c.disc(11,21,3.8,'A');
        c.spine(new double[][]{{12,20},{17,16},{21,12},{25,8},{29,4}},new double[]{5,4.5,4,3,0.8},'B');
        c.polygonClear(new double[][]{{17,15},{21,11},{24,12},{20,16}});
        c.spine(new double[][]{{12,19},{17,15},{21,11},{25,7},{29,3}},new double[]{1.2,1.1,1,0.8,0.4},'E');
        c.diamond(15,18,1.1,'A'); c.diamond(21,12,1.0,'A'); c.outline(); return c;
    }

    // A hooked reaper around a contained soul lantern.
    private static WeaponSpriteCanvas soulreaper() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();
        c.bar(5,29,18,9,3.4,'D'); c.diamond(4,30,2,'G'); c.ring(17,13,3.8,1.1,'G'); c.disc(17,13,2.3,'E');
        c.spine(new double[][]{{18,9},{14,5},{9,4},{5,7},{3,12}},new double[]{5,4.5,4,2.5,0.8},'B');
        c.spine(new double[][]{{18,8},{14,4},{9,3},{5,6},{2,12}},new double[]{1.2,1.2,1.1,0.8,0.4},'E');
        c.spark(9,4,1,'S'); c.outline(); return c;
    }

    private static WeaponSpriteCanvas cleaver() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();
        c.bar(4,28,10,22,4,'D'); c.diamond(3,29,2,'G');
        c.polygon(new double[][]{{10,12},{29,6},{30,16},{12,22}},'B'); c.polygon(new double[][]{{12,13},{28,8},{28,14},{13,19}},'I');
        for(int i=0;i<5;i++) { c.diamond(14+i*3,17-i,1.0,'A'); }
        c.discClear(21,9,1.5); c.discClear(26,11,1.3); c.spine(new double[][]{{12,21},{29,15}},new double[]{1.5,1.4},'E'); c.outline(); return c;
    }

    private static WeaponSpriteCanvas aegis() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas(); double[][] shield={{17,2},{25,5},{29,13},{25,23},{17,30},{9,23},{5,13},{9,5}};
        c.polygon(shield,'B'); c.polygon(new double[][]{{17,4},{23,7},{26,13},{23,21},{17,27},{11,21},{8,13},{11,7}},'I');
        c.ring(17,14,5.6,1.8,'G'); c.disc(17,14,3.8,'A'); c.diamond(17,14,2.4,'E');
        for(int i=0;i<5;i++) c.box(17,14, i*72, 8, .8, i%2==0?'G':'A'); c.outline(); return c;
    }

    private static WeaponSpriteCanvas everguard() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas(); c.bar(5,29,10,23,4,'D'); c.diamond(4,30,2,'G');
        c.polygon(new double[][]{{10,21},{16,15},{21,9},{27,5},{29,8},{23,14},{18,20},{13,25}},'B');
        c.box(12,22,45,7,2.3,'G');
        for(int i=0;i<5;i++) { c.box(15+i*2.6,18-i*2.7,-45,3.5,1.1, i%2==0?'A':'E'); }
        c.disc(19,13,2.5,'A'); c.diamond(19,13,1.2,'E'); c.outline(); return c;
    }

    private static WeaponSpriteCanvas bloodfire() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas(); c.bar(5,29,10,23,4,'D'); c.diamond(4,30,2,'G');
        c.spine(new double[][]{{11,22},{15,18},{19,14},{23,10},{29,5}},new double[]{6,5.5,5,4,0.8},'B');
        for(int i=0;i<4;i++) { c.polygon(new double[][]{{13+i*3.5,18-i*3.3},{10+i*3.5,14-i*3.3},{15+i*3.5,16-i*3.3}},'E'); c.diamond(14+i*3.5,18-i*3.3,1,'A'); }
        c.spine(new double[][]{{11,21},{15,17},{19,13},{23,9},{29,4}},new double[]{1.4,1.3,1.2,1,.4},'E'); c.outline(); return c;
    }

    private static WeaponSpriteCanvas godslayer(int stage) {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas(); c.bar(4,29,10,23,4,'D'); c.diamond(3,30,2,'G');
        c.box(11,21,45,8,2,'G'); c.spine(new double[][]{{12,21},{17,16},{22,11},{27,6},{30,3}},new double[]{6,6,5.5,4,stage==5?1.2:.8},'B');
        c.spine(new double[][]{{12,20},{17,15},{22,10},{27,5},{30,2}},new double[]{1.2,1.2,1.1,1,.4},'E'); c.diamond(11,21,stage>=2?2:1.2,'E');
        for(int i=0;i<stage;i++) { c.diamond(14+i*3.2,18-i*3.3,1.0,'G'); }
        if(stage>=2){c.polygon(new double[][]{{7,18},{3,12},{9,16}},'G'); c.polygon(new double[][]{{16,25},{23,24},{18,21}},'G');}
        if(stage>=4){for(int i=0;i<stage;i++) c.polygon(new double[][]{{16+i*2.5,15-i*2.5},{16+i*2.5,10-i*2.5},{19+i*2.5,14-i*2.5}},'E');}
        if(stage>=5){c.polygon(new double[][]{{7,17},{1,8},{10,14}},'B'); c.polygon(new double[][]{{16,25},{27,22},{18,20}},'B');}
        c.outline(); return c;
    }

    private static List<Map<Character, Color>> mythPalette(int stage) {
        List<Map<Character, Color>> result = new ArrayList<>();
        int[] hues={0x7e4ac7,0xc38aff,0xf2d5ff,0x9a55e0};
        for(int i=0;i<4;i++) result.add(shift(DARK,'E',rgb(hues[i]),'S',rgba(stage==5&&i==2?0xffffff:hues[i],stage==5?255:220),'G',rgb(stage>=4?0xd5aa5c:0x9f7745)));
        return result;
    }

    private static WeaponSpriteCanvas eclipse() {
        WeaponSpriteCanvas c=new WeaponSpriteCanvas(); c.bar(5,29,10,23,4,'D'); c.diamond(4,30,2,'G');
        c.ring(18,13,8,2.2,'A'); c.arc(18,13,8,2.6,210,45,'E'); c.discClear(18,13,5.8);
        c.spine(new double[][]{{11,22},{16,17},{21,12},{26,7},{30,3}},new double[]{5,5,4.5,3.3,.8},'B');
        c.spine(new double[][]{{11,20},{16,15},{21,10},{26,5},{30,2}},new double[]{1.2,1.2,1.1,.9,.4},'I'); c.diamond(18,13,2.0,'S'); c.outline(); return c;
    }

    private static WeaponSpriteCanvas bow(int draw) {
        WeaponSpriteCanvas c=new WeaponSpriteCanvas();
        // This bow deliberately aims along X.  Its y=16 symmetry is part of the corrected hand pose
        // contract in AethernoxBowResourceWiringTest, so every decorative element is mirrored about it.
        // The limbs stay perfectly mirrored while the string/tension core advances; a radius change at 32px
        // produces uneven endpoint rasterisation and makes the deliberately axis-aligned bow look crooked.
        double bend=0;
        c.arc(16,16,11+bend,3.2,120,240,'B'); c.arc(16,16,8+bend,1.2,120,240,'G');
        c.bar(6,16,26,16,1.0,'E'); c.ring(16,16,4.8,0.8,'I'); c.ring(16,16,3.5,1.2,'A'); c.diamond(16,16,2.0,'S');
        c.bar(10,12,10,20,0.8,'I'); c.bar(21,12,21,20,0.8,'I');
        if(draw>0){ c.bar(16,16,16-draw*3,16,0.8,'I'); c.diamond(16-draw*3,16,1.0,'E'); }
        c.outline(); return c;
    }
}

/** Generates the endgame sprites that do not have an older faction generator. */
class FactionVisualAssetGeneratorTest {
    @Test
    void writesEclipseAndAethernoxFinalArt() {
        FactionVisualAssetGenerator.writeEndgame();
    }
}
