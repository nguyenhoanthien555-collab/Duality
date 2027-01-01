package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Headless verification of the g1_skinning shader assets. The GLSL cannot be
 * compiled without a GL context, so these tests pin the structural contract
 * the runtime depends on: every GLSL uniform and sampler has a JSON entry,
 * the attribute list matches the vertex format, and the parity-critical
 * shader lines are present as written.
 */
class GpuSkinningShaderAssetsTest {
    private static final Path ROOT = Path.of(
            "src/main/resources/assets/duality_warden_dragon/shaders/core");
    private static final Path JSON = ROOT.resolve("g1_skinning.json");
    private static final Path VSH = ROOT.resolve("g1_skinning.vsh");
    private static final Path FSH = ROOT.resolve("g1_skinning.fsh");

    private static final Pattern UNIFORM_PATTERN = Pattern.compile(
            "^uniform\\s+(?!sampler)(\\w+)\\s+(\\w+)(?:\\[(\\d+)\\])?\\s*;",
            Pattern.MULTILINE);
    private static final Pattern SAMPLER_PATTERN = Pattern.compile(
            "^uniform\\s+sampler2D\\s+(\\w+)\\s*;", Pattern.MULTILINE);
    private static final Pattern GLSL_IN_PATTERN = Pattern.compile(
            "^in\\s+\\w+\\s+(\\w+)\\s*;", Pattern.MULTILINE);

    @Test
    void shaderNameStaysNonNamespaced() {
        // ShaderInstance concatenates plain paths into a ResourceLocation; a
        // colon would put a '/' inside the namespace and throw.
        assertFalse(GpuSkinningShader.SHADER_NAME.contains(":"));
        assertEquals("g1_skinning", GpuSkinningShader.SHADER_NAME);
    }

    @Test
    void jsonMatchesFormatAttributesAndCarriesEveryUniform()
            throws IOException {
        JsonObject json = JsonParser.parseString(
                Files.readString(JSON, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("g1_skinning", json.get("vertex").getAsString());
        assertEquals("g1_skinning", json.get("fragment").getAsString());

        // The attributes array is the gate for attribute binding; its names
        // must be the vertex format's element names in order.
        JsonArray attributes = json.getAsJsonArray("attributes");
        assertEquals(GpuSkinningFormat.G1_GPU_SKINNED.getElementAttributeNames(),
                strings(attributes));

        Set<String> samplers = new HashSet<>();
        for (JsonElement element : json.getAsJsonArray("samplers")) {
            samplers.add(element.getAsJsonObject().get("name").getAsString());
        }

        JsonObject uniformsByName = new JsonObject();
        for (JsonElement element : json.getAsJsonArray("uniforms")) {
            JsonObject uniform = element.getAsJsonObject();
            uniformsByName.add(uniform.get("name").getAsString(), uniform);
        }

        // The skin uniform must be a 111-matrix array: 111 * 16 floats.
        JsonObject skin = uniformsByName.getAsJsonObject("uSkinMatrices");
        assertEquals("matrix4x4", skin.get("type").getAsString());
        assertEquals(111 * 16, skin.get("count").getAsInt());
        JsonObject poseNormal = uniformsByName.getAsJsonObject("uPoseNormalMat");
        assertEquals("matrix3x3", poseNormal.get("type").getAsString());
        assertEquals(9, poseNormal.get("count").getAsInt());
        for (String overlay : new String[] {"OverlayUV", "LightUV"}) {
            JsonObject uniform = uniformsByName.getAsJsonObject(overlay);
            assertEquals("float", uniform.get("type").getAsString());
            assertEquals(2, uniform.get("count").getAsInt());
        }
        // Everything drawWithShader fills in must exist as well.
        for (String standard : new String[] {"ModelViewMat", "ProjMat",
                "IViewRotMat", "ColorModulator", "Light0_Direction",
                "Light1_Direction", "FogStart", "FogEnd", "FogColor",
                "FogShape"}) {
            assertTrue(uniformsByName.has(standard), "missing " + standard);
        }

        // Every uniform and sampler the GLSL declares must have a JSON entry,
        // otherwise it can never be set and silently reads as zero.
        String vsh = Files.readString(VSH, StandardCharsets.UTF_8);
        String fsh = Files.readString(FSH, StandardCharsets.UTF_8);
        Set<String> declaredUniforms = new LinkedHashSet<>();
        for (String source : new String[] {vsh, fsh}) {
            Matcher matcher = UNIFORM_PATTERN.matcher(source);
            while (matcher.find()) {
                String arraySize = matcher.group(3);
                assertTrue(arraySize == null || arraySize.equals("111"),
                        "array uniforms must declare 111 entries: "
                                + matcher.group(2));
                declaredUniforms.add(matcher.group(2));
            }
            Matcher sampler = SAMPLER_PATTERN.matcher(source);
            while (sampler.find()) {
                assertTrue(samplers.contains(sampler.group(1)),
                        "GLSL sampler " + sampler.group(1)
                                + " has no JSON entry");
            }
        }
        for (String declared : declaredUniforms) {
            assertTrue(uniformsByName.has(declared),
                    "GLSL uniform " + declared + " has no JSON entry");
        }
        for (String name : uniformsByName.keySet()) {
            assertTrue(declaredUniforms.contains(name),
                    "JSON uniform " + name + " is not declared in the GLSL");
        }
    }

    @Test
    void vertexShaderDeclaresTheFormatInputsAndParityLines()
            throws IOException {
        String vsh = Files.readString(VSH, StandardCharsets.UTF_8);
        Set<String> inputs = new LinkedHashSet<>();
        Matcher matcher = GLSL_IN_PATTERN.matcher(vsh);
        while (matcher.find()) {
            inputs.add(matcher.group(1));
        }
        assertEquals(Set.of("Position", "UV0", "Normal", "SkinBonesLo",
                "SkinBonesHi", "SkinWeightsLo", "SkinWeightsHi"), inputs);

        // The lines that make the GPU output match the CPU path (rigid-bone optimized fast path):
        assertTrue(vsh.contains("uniform mat4 uSkinMatrices[111];"));
        assertTrue(vsh.contains("uniform mat3 uPoseNormalMat;"));
        assertTrue(vsh.contains("if (w > 0.0001)"));
        assertTrue(vsh.contains("mat3(skin) * Normal"));
        String vshCode = vsh.replaceAll("//[^\\r\\n]*", "");
        assertFalse(vshCode.contains("inverse("), "8x per-vertex inverse(mat3) eliminated for rigid bones");
        assertTrue(vsh.contains("normalLen > 1.0e-6"));
        assertTrue(vsh.contains("vec4 viewPosition = ModelViewMat * skinnedPosition;"));
        assertTrue(vsh.contains("gl_Position = ProjMat * viewPosition;"));
        assertTrue(vsh.contains("vec3 viewNormal = uPoseNormalMat * skinnedNormal;"));
        assertTrue(vsh.contains("normal = ProjMat * vec4(viewNormal, 0.0);"));
        assertTrue(vsh.contains("minecraft_mix_light(Light0_Direction, Light1_Direction, viewNormal, vec4(1.0));"));
        assertTrue(vsh.contains("texelFetch(Sampler2, ivec2(LightUV) / 16, 0)"));
        assertTrue(vsh.contains("texelFetch(Sampler1, ivec2(OverlayUV), 0)"));
        assertTrue(vsh.contains("#moj_import <light.glsl>"));
        assertTrue(vsh.contains("#moj_import <fog.glsl>"));
    }

    @Test
    void fragmentShaderCombinesSolidAndEmissiveBeforeFog() throws IOException {
        String fsh = Files.readString(FSH, StandardCharsets.UTF_8);
        assertTrue(fsh.contains("#moj_import <fog.glsl>"));
        assertTrue(fsh.contains("uniform sampler2D Sampler0;"));
        assertTrue(fsh.contains("uniform sampler2D Sampler3;"));
        assertTrue(fsh.contains("uniform float GlowStrength;"));
        assertTrue(fsh.contains("texture(Sampler3, texCoord0)"));
        assertTrue(fsh.indexOf("color.rgb +=") > fsh.indexOf("color *= lightMapColor;"));
        assertTrue(fsh.indexOf("color.rgb +=") < fsh.indexOf("fragColor = linear_fog"));
        assertTrue(fsh.contains("vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;"));
        assertTrue(fsh.contains("color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);"));
        assertTrue(fsh.contains("color *= lightMapColor;"));
        assertTrue(fsh.contains("fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);"));
        assertEquals(1, countOccurrences(fsh, "void main()"));
    }

    @Test
    void varyingsCrossTheStageBoundarySymmetrically() throws IOException {
        String vsh = Files.readString(VSH, StandardCharsets.UTF_8);
        String fsh = Files.readString(FSH, StandardCharsets.UTF_8);
        Set<String> outs = declaredNames(vsh, "^out\\s+\\w+\\s+(\\w+)\\s*;");
        Set<String> ins = declaredNames(fsh, "^in\\s+\\w+\\s+(\\w+)\\s*;");
        assertEquals(Set.of("vertexDistance", "vertexColor", "lightMapColor",
                "overlayColor", "texCoord0", "normal"), outs);
        assertEquals(outs, ins);
    }

    private static Set<String> declaredNames(String source, String pattern) {
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = Pattern.compile(pattern, Pattern.MULTILINE)
                .matcher(source);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    private static List<String> strings(JsonArray array) {
        return array.asList().stream().map(JsonElement::getAsString).toList();
    }

    private static int countOccurrences(String source, String token) {
        int count = 0;
        for (int index = source.indexOf(token); index >= 0;
                index = source.indexOf(token, index + token.length())) {
            count++;
        }
        return count;
    }
}
