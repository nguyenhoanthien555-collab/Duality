#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

in vec3 Position;
in vec2 UV0;
in vec3 Normal;
in vec4 SkinBonesLo;
in vec4 SkinBonesHi;
in vec4 SkinWeightsLo;
in vec4 SkinWeightsHi;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform int FogShape;

uniform mat4 uSkinMatrices[111];
uniform mat3 uPoseNormalMat;

uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

uniform vec2 OverlayUV;
uniform vec2 LightUV;

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;
out vec4 normal;

void main() {
    // Bind-pose linear-blend skinning optimized for rigid bone transforms: skip
    // zero-weight padding influences (> 0.0001) and transform normals directly
    // by mat3(uSkinMatrices[idx]) without 8x inverse(mat3) per vertex.
    vec4 bindPosition = vec4(Position, 1.0);
    vec4 skinnedPosition = vec4(0.0);
    vec3 skinnedNormal = vec3(0.0);
    float bones[8] = float[8](
        SkinBonesLo.x, SkinBonesLo.y, SkinBonesLo.z, SkinBonesLo.w,
        SkinBonesHi.x, SkinBonesHi.y, SkinBonesHi.z, SkinBonesHi.w
    );
    float weights[8] = float[8](
        SkinWeightsLo.x, SkinWeightsLo.y, SkinWeightsLo.z, SkinWeightsLo.w,
        SkinWeightsHi.x, SkinWeightsHi.y, SkinWeightsHi.z, SkinWeightsHi.w
    );
    for (int i = 0; i < 8; i++) {
        float w = weights[i];
        if (w > 0.0001) {
            mat4 skin = uSkinMatrices[int(bones[i])];
            skinnedPosition += (skin * bindPosition) * w;
            skinnedNormal += (mat3(skin) * Normal) * w;
        }
    }
    float normalLen = length(skinnedNormal);
    skinnedNormal = normalLen > 1.0e-6 ? skinnedNormal / normalLen : Normal;

    // The pose arrives as ModelViewMat, exactly the matrix the CPU path bakes
    // into every vertex, so viewPosition and viewNormal match the CPU-emitted
    // attribute values vertex for vertex.
    vec4 viewPosition = ModelViewMat * skinnedPosition;
    gl_Position = ProjMat * viewPosition;
    vec3 viewNormal = uPoseNormalMat * skinnedNormal;

    // Vanilla's fog_distance uses an identity ModelViewMat for entity draws,
    // where its pos argument is already view-space; this is the same
    // computation stated directly over viewPosition.
    vec3 worldRelative = IViewRotMat * viewPosition.xyz;
    if (FogShape == 0) {
        vertexDistance = length(worldRelative);
    } else {
        float distXZ = length(IViewRotMat * vec3(viewPosition.x, 0.0, viewPosition.z));
        float distY = length(IViewRotMat * vec3(0.0, viewPosition.y, 0.0));
        vertexDistance = max(distXZ, distY);
    }

    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, viewNormal, vec4(1.0));
    lightMapColor = texelFetch(Sampler2, ivec2(LightUV) / 16, 0);
    overlayColor = texelFetch(Sampler1, ivec2(OverlayUV), 0);
    texCoord0 = UV0;
    normal = ProjMat * vec4(viewNormal, 0.0);
}
