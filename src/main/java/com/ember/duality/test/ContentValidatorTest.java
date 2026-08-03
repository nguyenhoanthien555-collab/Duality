package com.ember.duality.test;

import com.ember.duality.boss.BossProfile;
import com.ember.duality.boss.BossRegistry;
import com.ember.duality.content.*;
import com.ember.duality.threat.ThreatTier;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Validates content loader, validator, and registry integration.
 * Tests both happy path and error cases. Run via the /duality validate
 * command or automatically during debug mode startup.
 */
public final class ContentValidatorTest {

    private ContentValidatorTest() {}

    /** Run all validation tests. Returns number of failures. */
    public static int runAll() {
        int failures = 0;
        failures += testValidBossJson();
        failures += testMissingDisplayName();
        failures += testInvalidEnum();
        failures += testMissingId();
        failures += testValidLootJson();
        failures += testValidSoundJson();
        failures += testInvalidPriority();
        failures += testContentExceptionMessage();
        failures += testContentReferenceEquality();
        failures += testContentRegistryTracksErrors();
        return failures;
    }

    private static int testValidBossJson() {
        JsonObject json = new JsonObject();
        json.addProperty("displayName", "Test Boss");
        json.addProperty("threatTier", "LEGENDARY");
        json.addProperty("maxPhaseCount", 3);
        List<ContentException> errors = ContentValidator.validate("test", "duality:test_boss", json, ContentSource.ContentType.BOSS);
        return assertEmpty(errors, "testValidBossJson");
    }

    private static int testMissingDisplayName() {
        JsonObject json = new JsonObject();
        json.addProperty("threatTier", "LEGENDARY");
        List<ContentException> errors = ContentValidator.validate("test", "duality:no_name", json, ContentSource.ContentType.BOSS);
        return assertNotEmpty(errors, "testMissingDisplayName");
    }

    private static int testInvalidEnum() {
        JsonObject json = new JsonObject();
        json.addProperty("displayName", "Bad Boss");
        json.addProperty("threatTier", "INVALID_TIER");
        List<ContentException> errors = ContentValidator.validate("test", "duality:bad_enum", json, ContentSource.ContentType.BOSS);
        return assertNotEmpty(errors, "testInvalidEnum");
    }

    private static int testMissingId() {
        List<ContentException> errors = ContentValidator.validate("test", "", new JsonObject(), ContentSource.ContentType.BOSS);
        return assertNotEmpty(errors, "testMissingId");
    }

    private static int testValidLootJson() {
        JsonObject json = new JsonObject();
        json.addProperty("displayName", "Fragment");
        json.addProperty("tier", "MYTHIC");
        json.addProperty("type", "ITEM");
        List<ContentException> errors = ContentValidator.validate("test", "duality:loot", json, ContentSource.ContentType.LOOT);
        return assertEmpty(errors, "testValidLootJson");
    }

    private static int testValidSoundJson() {
        JsonObject json = new JsonObject();
        json.addProperty("category", "COMBAT");
        json.addProperty("priority", "HIGH");
        json.addProperty("volume", 0.8);
        List<ContentException> errors = ContentValidator.validate("test", "duality:sound", json, ContentSource.ContentType.SOUND);
        return assertEmpty(errors, "testValidSoundJson");
    }

    private static int testInvalidPriority() {
        JsonObject json = new JsonObject();
        json.addProperty("category", "COMBAT");
        json.addProperty("priority", "INVALID");
        List<ContentException> errors = ContentValidator.validate("test", "duality:bad", json, ContentSource.ContentType.SOUND);
        return assertNotEmpty(errors, "testInvalidPriority");
    }

    private static int testContentExceptionMessage() {
        ContentException ex = new ContentException("src", "entry", ContentException.ContentErrorType.DUPLICATE_ID, "Exists");
        if (!ex.getMessage().contains("DUPLICATE_ID")) { System.err.println("FAIL testContentExceptionMessage"); return 1; }
        if (!"src".equals(ex.getSourceId())) { System.err.println("FAIL testContentExceptionMessage sourceId"); return 1; }
        System.out.println("PASS testContentExceptionMessage");
        return 0;
    }

    private static int testContentReferenceEquality() {
        ContentReference a = ContentReference.of("duality:test", ContentReference.ContentRefType.BOSS);
        ContentReference b = ContentReference.of("duality:test", ContentReference.ContentRefType.BOSS);
        ContentReference c = ContentReference.of("duality:test", ContentReference.ContentRefType.SOUND);
        if (!a.equals(b)) { System.err.println("FAIL testContentReferenceEquality (equals)"); return 1; }
        if (a.equals(c)) { System.err.println("FAIL testContentReferenceEquality (not equals)"); return 1; }
        System.out.println("PASS testContentReferenceEquality");
        return 0;
    }

    private static int testContentRegistryTracksErrors() {
        ContentRegistry.clear();
        ContentRegistry.addError(new ContentException("t", "e", ContentException.ContentErrorType.PARSE_ERROR, "Bad"));
        if (!ContentRegistry.hasErrors()) { System.err.println("FAIL testContentRegistryTracksErrors"); return 1; }
        if (ContentRegistry.getErrorCount() != 1) { System.err.println("FAIL testContentRegistryTracksErrors count"); return 1; }
        ContentRegistry.clear();
        System.out.println("PASS testContentRegistryTracksErrors");
        return 0;
    }

    private static int assertEmpty(List<?> list, String name) {
        if (list.isEmpty()) { System.out.println("PASS " + name); return 0; }
        System.err.println("FAIL " + name + ": expected empty, got " + list.size() + " errors");
        return 1;
    }

    private static int assertNotEmpty(List<?> list, String name) {
        if (!list.isEmpty()) { System.out.println("PASS " + name); return 0; }
        System.err.println("FAIL " + name + ": expected errors, got none");
        return 1;
    }
}
