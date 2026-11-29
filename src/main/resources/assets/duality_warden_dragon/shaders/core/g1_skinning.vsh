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
    // Bind-pose linear-blend skinning - the exact operation CpuLinearBlendSkinner
    // runs per influence: positions blend the raw skin matrices, normals blend
    // each influence's inverse transpose and are normalized only after the
    // weighted sum. Influence slots past the vertex's count carry weight 0.0,
    // so their padded bone-0 matrices contribute nothing.
    vec4 bindPosition = vec4(Position, 1.0);
    vec4 skinnedPosition =
        (uSkinMatrices[int(SkinBonesLo.x)] * bindPosition) * SkinWeightsLo.x +
        (uSkinMatrices[int(SkinBonesLo.y)] * bindPosition) * SkinWeightsLo.y +
        (uSkinMatrices[int(SkinBonesLo.z)] * bindPosition) * SkinWeightsLo.z +
        (uSkinMatrices[int(SkinBonesLo.w)] * bindPosition) * SkinWeightsLo.w +
        (uSkinMatrices[int(SkinBonesHi.x)] * bindPosition) * SkinWeightsHi.x +
        (uSkinMatrices[int(SkinBonesHi.y)] * bindPosition) * SkinWeightsHi.y +
        (uSkinMatrices[int(SkinBonesHi.z)] * bindPosition) * SkinWeightsHi.z +
        (uSkinMatrices[int(SkinBonesHi.w)] * bindPosition) * SkinWeightsHi.w;
    vec3 skinnedNormal =
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesLo.x)]))) * Normal) * SkinWeightsLo.x +
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesLo.y)]))) * Normal) * SkinWeightsLo.y +
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesLo.z)]))) * Normal) * SkinWeightsLo.z +
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesLo.w)]))) * Normal) * SkinWeightsLo.w +
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesHi.x)]))) * Normal) * SkinWeightsHi.x +
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesHi.y)]))) * Normal) * SkinWeightsHi.y +
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesHi.z)]))) * Normal) * SkinWeightsHi.z +
        (transpose(inverse(mat3(uSkinMatrices[int(SkinBonesHi.w)]))) * Normal) * SkinWeightsHi.w;
    skinnedNormal = normalize(skinnedNormal);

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
