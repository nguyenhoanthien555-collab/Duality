package com.ember.duality.element.skill.loader;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads the shipped skill JSON through the real {@link SkillLoader} for tests outside this package.
 *
 * <p>{@code SkillLoader.apply} is {@code protected}, which the two suites in this package can reach and
 * nothing else can. Rather than move an audio or targeting test into the loader package to borrow that
 * access, or widen the loader's own visibility for the sake of tests, the access lives here once.
 *
 * <p>The file list is read off the resource directory rather than hard-coded, so a skill added to the
 * datapack is loaded by every suite that goes through this fixture without anyone remembering to add it
 * to a list. This works because Gradle puts main resources on the test classpath as a directory.
 */
public final class ShippedSkills {

    private static final String DIR = "data/duality/duality/skills";

    private ShippedSkills() {}

    /**
     * Parses every shipped skill into {@code ElementSkillRegistry} and returns how many files were read.
     * Callers are expected to {@code ElementSkillRegistry.clear()} in {@code @AfterAll}.
     */
    public static int loadAll() {
        List<String> names = names();
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        for (String name : names) {
            files.put(new ResourceLocation("duality", name), read(name));
        }
        SkillLoader.INSTANCE.apply(files, null, null);
        return files.size();
    }

    /** The file names, without {@code .json}, of every skill the mod ships. */
    public static List<String> names() {
        URL url = ShippedSkills.class.getClassLoader().getResource(DIR);
        if (url == null) throw new AssertionError("Missing skill resource directory: " + DIR);
        if (!"file".equals(url.getProtocol())) {
            throw new AssertionError("Skill resources are not an unpacked directory: " + url);
        }
        String[] entries;
        try {
            entries = new File(url.toURI()).list();
        } catch (Exception e) {
            throw new AssertionError("Could not list " + DIR, e);
        }
        if (entries == null) throw new AssertionError("Could not list " + DIR);

        List<String> names = new ArrayList<>();
        for (String entry : entries) {
            if (entry.endsWith(".json")) names.add(entry.substring(0, entry.length() - ".json".length()));
        }
        if (names.isEmpty()) throw new AssertionError("No skill JSON found under " + DIR);
        names.sort(String::compareTo);
        return names;
    }

    private static JsonElement read(String name) {
        String path = DIR + "/" + name + ".json";
        try (InputStream stream = ShippedSkills.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) throw new AssertionError("Missing skill file: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError("Could not read " + path, e);
        }
    }
}
