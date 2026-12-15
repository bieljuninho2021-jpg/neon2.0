package com.asfaltoneon.game.engine

import android.opengl.GLES30
import android.util.Log

class ShaderProgram(
    val name: String,
    vertexSource: String,
    fragmentSource: String
) {
    var programId: Int = 0
        private set
    var errorMessage: String? = null
        private set

    init {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        if (vs != 0 && fs != 0) {
            programId = GLES30.glCreateProgram()
            GLES30.glAttachShader(programId, vs)
            GLES30.glAttachShader(programId, fs)
            GLES30.glLinkProgram(programId)

            val linkStatus = IntArray(1)
            GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                val log = GLES30.glGetProgramInfoLog(programId)
                errorMessage = "Link error ($name): $log"
                Log.e("AsfaltoNeonGL", errorMessage!!)
                GLES30.glDeleteProgram(programId)
                programId = 0
            }
        }
        if (vs != 0) GLES30.glDeleteShader(vs)
        if (fs != 0) GLES30.glDeleteShader(fs)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            val kind = if (type == GLES30.GL_VERTEX_SHADER) "VS" else "FS"
            errorMessage = "Compile error ($name $kind): $log"
            Log.e("AsfaltoNeonGL", errorMessage!!)
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    fun use() {
        if (programId != 0) GLES30.glUseProgram(programId)
    }

    fun getUniform(uName: String): Int = if (programId != 0) GLES30.glGetUniformLocation(programId, uName) else -1

    fun release() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
    }
}

object Shaders {
    val SHADOW_VS = """
        #version 300 es
        layout(location = 0) in vec3 aPos;
        uniform mat4 uLightMVP;
        void main() {
            gl_Position = uLightMVP * vec4(aPos, 1.0);
        }
    """.trimIndent()

    val SHADOW_FS = """
        #version 300 es
        precision highp float;
        void main() {
        }
    """.trimIndent()

    val SKY_VS = """
        #version 300 es
        layout(location = 0) in vec3 aPos;
        out vec3 vDir;
        uniform mat4 uInvVP;
        void main() {
            gl_Position = vec4(aPos.xy, 0.9999, 1.0);
            vec4 world = uInvVP * vec4(aPos.xy, 1.0, 1.0);
            vDir = world.xyz / world.w;
        }
    """.trimIndent()

    val SKY_FS = """
        #version 300 es
        precision highp float;
        in vec3 vDir;
        out vec4 fragColor;
        uniform vec3 uSkyTop;
        uniform vec3 uSkyHorizon;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform float uNightFactor;

        void main() {
            vec3 d = normalize(vDir);
            float h = clamp(d.y, 0.0, 1.0);
            vec3 col = mix(uSkyHorizon, uSkyTop, pow(h, 0.50));

            // Atmospheric Mie scattering & God-ray glow around Sun/Moon
            float sunDot = max(dot(d, normalize(uSunDir)), 0.0);
            float disc = smoothstep(0.9975, 0.9993, sunDot);
            float mie = pow(sunDot, 8.0) * 0.28 + pow(sunDot, 48.0) * 0.45;
            col += uSunColor * (disc * 1.8 + mie) * clamp(uSunIntensity + 0.15, 0.0, 1.3);

            // Subtle horizon haze band
            float horizonBand = exp(-abs(d.y) * 10.0) * 0.22;
            col = mix(col, uSkyHorizon * 1.15, horizonBand);

            // Subtle stars at night
            if (uNightFactor > 0.1 && d.y > 0.08) {
                vec2 starUv = floor(d.xz / (d.y + 0.1) * 160.0);
                float n = fract(sin(dot(starUv, vec2(12.9898, 78.233))) * 43758.5453);
                if (n > 0.994) {
                    col += vec3(0.85, 0.9, 1.0) * uNightFactor * 0.75;
                }
            }
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    val MAIN_VS = """
        #version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec3 aColor;
        layout(location = 3) in float aMatType;

        uniform mat4 uModel;
        uniform mat4 uVP;
        uniform mat4 uLightSpaceMatrix;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec3 vColor;
        out float vMatType;
        out vec4 vLightSpacePos;

        void main() {
            vec4 worldPos = uModel * vec4(aPos, 1.0);
            vWorldPos = worldPos.xyz;
            vNormal = normalize(mat3(uModel) * aNormal);
            vColor = aColor;
            vMatType = aMatType;
            vLightSpacePos = uLightSpaceMatrix * worldPos;
            gl_Position = uVP * worldPos;
        }
    """.trimIndent()

    val MAIN_FS = """
        #version 300 es
        precision highp float;
        precision highp sampler2DShadow;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec3 vColor;
        in float vMatType;
        in vec4 vLightSpacePos;

        out vec4 fragColor;

        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform vec3 uAmbientColor;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform float uNightFactor;
        uniform float uDeductionFactor;
        uniform float uHighlight;
        uniform float uWetness;
        uniform float uTime;

        uniform sampler2DShadow uShadowMap;
        uniform int uShadowsEnabled;

        #define MAX_POINT_LIGHTS 24
        uniform int uNumPointLights;
        uniform vec4 uPointLightPosRange[MAX_POINT_LIGHTS];
        uniform vec4 uPointLightColorInt[MAX_POINT_LIGHTS];

        float calcShadow(vec4 lightSpacePos, vec3 n, vec3 l) {
            if (uShadowsEnabled == 0) return 1.0;
            vec3 projCoords = lightSpacePos.xyz / lightSpacePos.w;
            projCoords = projCoords * 0.5 + 0.5;
            if (projCoords.x < 0.0 || projCoords.x > 1.0 || projCoords.y < 0.0 || projCoords.y > 1.0 || projCoords.z > 1.0) {
                return 1.0;
            }
            float bias = max(0.0022 * (1.0 - dot(n, l)), 0.0007);
            float texelSize = 1.0 / 2048.0;
            float shadow = 0.0;
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    shadow += texture(uShadowMap, vec3(projCoords.xy + vec2(float(x), float(y)) * texelSize, projCoords.z - bias));
                }
            }
            shadow /= 9.0;
            return mix(0.30, 1.0, shadow);
        }

        vec3 acesToneMap(vec3 x) {
            float a = 2.51;
            float b = 0.03;
            float c = 2.43;
            float d = 0.59;
            float e = 0.14;
            return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
        }

        void main() {
            vec3 n = normalize(vNormal);
            vec3 v = normalize(uCamPos - vWorldPos);
            vec3 baseColor = vColor;
            vec3 emissive = vec3(0.0);

            int mat = int(vMatType + 0.5);

            // 1 = Asphalt road with procedural grain, lane markings & wet puddles
            if (mat == 1) {
                float grain = fract(sin(dot(floor(vWorldPos.xz * 6.0), vec2(12.9898, 78.233))) * 43758.5453);
                baseColor *= (0.90 + grain * 0.20);
                float gx = abs(fract(vWorldPos.x * 0.05) - 0.5);
                float gz = abs(fract(vWorldPos.z * 0.05) - 0.5);
                float dashX = step(0.4, fract(vWorldPos.x * 0.25));
                float dashZ = step(0.4, fract(vWorldPos.z * 0.25));
                if ((gx < 0.015 && dashZ > 0.5) || (gz < 0.015 && dashX > 0.5)) {
                    baseColor = mix(baseColor, vec3(0.85, 0.78, 0.45), 0.75);
                }
                if (uWetness > 0.02) {
                    float puddle = sin(vWorldPos.x * 0.18) * cos(vWorldPos.z * 0.18);
                    float wetMask = smoothstep(-0.2, 0.4, puddle) * uWetness;
                    baseColor *= mix(1.0, 0.45, uWetness);
                    float fresnel = pow(1.0 - max(dot(n, v), 0.0), 3.0);
                    emissive += uFogColor * fresnel * wetMask * 0.75;
                }
            }
            // 5 = Bay water with animated waves & Fresnel
            else if (mat == 5) {
                float wave = sin(vWorldPos.x * 0.4 + uTime * 2.2) * cos(vWorldPos.z * 0.35 + uTime * 1.7);
                n = normalize(vec3(wave * 0.12, 1.0, wave * 0.12));
                float fresnel = pow(1.0 - max(dot(n, v), 0.0), 3.0);
                emissive += uFogColor * fresnel * 0.55;
            }
            // 2 = Building facade with procedural lit windows at night
            else if (mat == 2 && abs(n.y) < 0.5) {
                float wx = fract(vWorldPos.x * 0.35 + vWorldPos.z * 0.35);
                float wy = fract(vWorldPos.y * 0.28);
                if (wx > 0.2 && wx < 0.8 && wy > 0.22 && wy < 0.78) {
                    vec2 cell = floor(vec2(vWorldPos.x * 0.35 + vWorldPos.z * 0.35, vWorldPos.y * 0.28));
                    float rnd = fract(sin(dot(cell, vec2(127.1, 311.7))) * 43758.5453);
                    baseColor = mix(baseColor, vec3(0.12, 0.16, 0.22), 0.7);
                    if (rnd > 0.42 && uNightFactor > 0.05) {
                        emissive += vec3(1.0, 0.85, 0.63) * uNightFactor * 0.95;
                    }
                }
            }
            // 3 = Neon / Emissive
            else if (mat == 3) {
                emissive += baseColor * (0.65 + uNightFactor * 1.15);
            }

            // Directional Sun/Moon
            vec3 l = normalize(uSunDir);
            float ndotl = max(dot(n, l), 0.0);
            float shadow = calcShadow(vLightSpacePos, n, l);
            vec3 direct = uSunColor * uSunIntensity * ndotl * shadow;

            // Specular for car paint (mat == 4)
            vec3 spec = vec3(0.0);
            if (mat == 4) {
                vec3 h = normalize(l + v);
                float s = pow(max(dot(n, h), 0.0), 48.0);
                spec += uSunColor * uSunIntensity * s * 0.65 * shadow;
                // Subtle sky fresnel
                float fresnel = pow(1.0 - max(dot(n, v), 0.0), 3.0);
                emissive += uFogColor * fresnel * 0.25;
            }

            // Point lights
            vec3 pointAccum = vec3(0.0);
            for (int i = 0; i < MAX_POINT_LIGHTS; i++) {
                if (i >= uNumPointLights) break;
                vec4 posRange = uPointLightPosRange[i];
                vec4 colInt = uPointLightColorInt[i];
                vec3 toLight = posRange.xyz - vWorldPos;
                float dist = length(toLight);
                if (dist < posRange.w) {
                    vec3 pl = toLight / max(dist, 0.001);
                    float att = 1.0 - (dist / posRange.w);
                    att = att * att;
                    float pNdotL = max(dot(n, pl), 0.0);
                    pointAccum += colInt.rgb * colInt.a * att * pNdotL;
                }
            }

            // Hemisphere ambient + rim lighting for richer 3D depth
            vec3 hemiAmbient = mix(uAmbientColor * 0.75, uAmbientColor * 1.25, n.y * 0.5 + 0.5);
            float rim = pow(1.0 - max(dot(n, v), 0.0), 3.0) * 0.18;
            vec3 lit = baseColor * (hemiAmbient + direct + pointAccum) + spec + emissive + uFogColor * rim;

            // Deduction mode tint + highlight
            if (uDeductionFactor > 0.01) {
                float lum = dot(lit, vec3(0.299, 0.587, 0.114));
                vec3 detCol = mix(vec3(lum * 0.45, lum * 0.75, lum * 1.15), lit, 0.35);
                lit = mix(lit, detCol, uDeductionFactor);
                if (uHighlight > 0.5) {
                    lit += vec3(0.1, 0.9, 1.0) * 0.65 * uDeductionFactor;
                }
            }

            // Exponential height fog
            float distToCam = length(uCamPos - vWorldPos);
            float fogFactor = 1.0 - exp(-distToCam * uFogDensity);
            fogFactor = clamp(fogFactor, 0.0, 0.92);
            vec3 finalCol = mix(lit, uFogColor, fogFactor);

            // ACES Filmic tone mapping + gamma
            finalCol = acesToneMap(finalCol);
            finalCol = pow(finalCol, vec3(1.0 / 1.15));

            fragColor = vec4(finalCol, 1.0);
        }
    """.trimIndent()
}
