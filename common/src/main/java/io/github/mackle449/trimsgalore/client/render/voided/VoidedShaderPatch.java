package io.github.mackle449.trimsgalore.client.render.voided;

import io.github.mackle449.trimsgalore.trim.StyleEffect.EndPortal.Background;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns vanilla's {@code rendertype_end_portal} fragment shader, read from the client's resources at runtime (this
 * repo never contains it), into Voided's: the {@code COLORS} constant becomes a lookup into a color texture bound as
 * {@code Sampler2} ({@link VoidedColors#encode}), the sky sample turns gray unless the strip says {@code end_sky}, and star
 * speed, scale and layer range come from the same strip; everything else is vanilla's. Pure; the patch fails (empty) if
 * the source no longer has the shape it expects, and the caller then draws the trim unstyled.
 */
public final class VoidedShaderPatch {
	/** The sampler holding the 16 layer colors (2 texels each, see {@link VoidedColors#encode}). */
	public static final String COLORS_SAMPLER = "Sampler2";

	private static final Pattern COLORS_CONSTANT =
		Pattern.compile("const\\s+vec3\\s*\\[\\s*\\]\\s+COLORS\\s*=\\s*vec3\\s*\\[\\s*\\]\\s*\\(([^;]*)\\)\\s*;");
	private static final Pattern COLORS_USE = Pattern.compile("\\bCOLORS\\s*\\[");
	private static final Pattern LAST_SAMPLER = Pattern.compile("uniform\\s+sampler2D\\s+Sampler1\\s*;");
	private static final Pattern NUMBER = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

	/** Decodes one layer color: hi and lo bytes per channel, scaled by {@link VoidedColors#RANGE}. */
	private static final String LOOKUP = """
		uniform sampler2D %1$s;

		vec3 trimsgalore_layerColor(int i) {
		    vec3 hi = texelFetch(%1$s, ivec2(i * 2, 0), 0).rgb;
		    vec3 lo = texelFetch(%1$s, ivec2(i * 2 + 1, 0), 0).rgb;
		    return (hi * 65280.0 + lo * 255.0) / 65535.0 * %2$s;
		}
		""".formatted(COLORS_SAMPLER, VoidedColors.RANGE + ".0");

	private static final Pattern GAME_TIME = Pattern.compile("\\bGameTime\\b");
	/**
	 * Vanilla's {@code GameTime} plus the strip's pause offset ({@link VoidedColors#timeTexel}, 24 bits), wrapped like
	 * vanilla's: a singleplayer pause screen freezes {@code GameTime}, and the style clock keeps running there.
	 */
	private static final String TIME_FUNCTION = """

		float trimsgalore_gameTime() {
		    vec3 t = floor(texelFetch(%1$s, ivec2(%2$d, 0), 0).rgb * 255.0 + 0.5);
		    return fract(GameTime + (t.r * 65536.0 + t.g * 256.0 + t.b) / %3$s);
		}
		""".formatted(COLORS_SAMPLER, VoidedColors.TIME_TEXEL, VoidedColors.TIME_STEPS + ".0");
	private static final String SPEED_FUNCTION = """

		float trimsgalore_starSpeed() {
		    vec3 hi = texelFetch(%1$s, ivec2(%2$d, 0), 0).rgb;
		    float lo = texelFetch(%1$s, ivec2(%3$d, 0), 0).r;
		    return floor(hi.r * 65280.0 + lo * 255.0 + 0.5) / %4$s;
		}
		""".formatted(COLORS_SAMPLER, VoidedColors.TEXELS, VoidedColors.TEXELS + 1, "8192.0");

	/** Star scale and the star layer range (texels 33 and 34 of the strip, see {@link VoidedColors#STRIP_TEXELS}). */
	private static final String SETTINGS_FUNCTIONS = """

		float trimsgalore_starScale() {
		    vec3 t = texelFetch(%1$s, ivec2(%2$d, 0), 0).rgb;
		    return floor(t.r * 65280.0 + t.g * 255.0 + 0.5) / %3$s;
		}

		ivec2 trimsgalore_layerRange() {
		    vec3 t = texelFetch(%1$s, ivec2(%4$d, 0), 0).rgb;
		    return ivec2(int(floor(t.g * 255.0 + 0.5)) + 1, %5$d - int(floor(t.b * 255.0 + 0.5)));
		}

		vec4 trimsgalore_scaled(vec4 p) {
		    return vec4(p.xy / trimsgalore_starScale(), p.zw);
		}
		""".formatted(COLORS_SAMPLER, VoidedColors.TEXELS + 2, VoidedColors.SCALE_SCALE, VoidedColors.TEXELS + 1, VoidedColors.STAR_LAYERS);

	/**
	 * The sky sample, by the strip's background (texel 34, blue): vanilla's end sky texture is purple, so {@code sky}
	 * takes only its weighted gray ({@link VoidedColors#skyGray}) and the palette sets the hue; {@code end_sky} keeps the
	 * texture's colors.
	 */
	private static final String SKY_FUNCTION = """

		vec4 trimsgalore_sky(vec4 sky) {
		    if (int(texelFetch(%1$s, ivec2(%2$d, 0), 0).b * 255.0 + 0.5) == %6$d) {
		        return sky;
		    }
		    return vec4(vec3(dot(sky.rgb, vec3(%3$s, %4$s, %5$s))), sky.a);
		}
		""".formatted(COLORS_SAMPLER, VoidedColors.TEXELS + 2, VoidedColors.LUMA[0], VoidedColors.LUMA[1], VoidedColors.LUMA[2],
			Background.END_SKY.ordinal());

	private static final Pattern STAR_LOOP = Pattern.compile("for\\s*\\(\\s*int\\s+i\\s*=\\s*0\\s*;\\s*i\\s*<\\s*PORTAL_LAYERS\\s*;\\s*i\\s*\\+\\+\\s*\\)\\s*\\{");
	private static final Pattern SKY_SAMPLE = Pattern.compile("textureProj\\s*\\(\\s*Sampler0\\s*,\\s*texProj0\\s*\\)");
	private static final Pattern STAR_SAMPLE = Pattern.compile("texProj0(\\s*\\*\\s*end_portal_layer)");

	private static final Pattern POSITION_IN = Pattern.compile("layout\\s*\\(\\s*location\\s*=\\s*0\\s*\\)\\s*in\\s+vec3\\s+Position\\s*;");
	private static final Pattern TEX_PROJ = Pattern.compile("texProj0\\s*=\\s*projection_from_position\\s*\\(\\s*gl_Position\\s*\\)\\s*;");

	private VoidedShaderPatch() {
	}

	/** The patched source, or empty if {@code vanilla} lacks the {@code COLORS} constant or the {@code Sampler1} uniform. */
	public static Optional<String> patch(String vanilla) {
		Matcher constant = COLORS_CONSTANT.matcher(vanilla);
		if (!constant.find() || !LAST_SAMPLER.matcher(vanilla).find()) {
			return Optional.empty();
		}
		String out = vanilla.substring(0, constant.start()) + vanilla.substring(constant.end());
		if (!COLORS_USE.matcher(out).find()) {
			return Optional.empty();
		}
		// Star speed scales the shader's game time plus the pause offset (texels of the strip, see VoidedColors.STRIP_TEXELS).
		if (!GAME_TIME.matcher(out).find()) {
			return Optional.empty();
		}
		out = GAME_TIME.matcher(out).replaceAll("(trimsgalore_gameTime() * trimsgalore_starSpeed())");
		// Star scale divides the star-space coordinate (xy; w stays, it is the projection) for the sky and every layer, and
		// the layer range skips star layer k = i + 1 outside min..max (the sky always draws), as the workbench does.
		Matcher loop = STAR_LOOP.matcher(out);
		if (!loop.find() || !SKY_SAMPLE.matcher(out).find() || !STAR_SAMPLE.matcher(out).find()) {
			return Optional.empty();
		}
		out = out.substring(0, loop.end())
			+ "\n        if (i + 1 < trimsgalore_layerRange().x || i + 1 > trimsgalore_layerRange().y) {\n            continue;\n        }"
			+ out.substring(loop.end());
		out = SKY_SAMPLE.matcher(out).replaceAll("trimsgalore_sky(textureProj(Sampler0, trimsgalore_scaled(texProj0)))");
		out = STAR_SAMPLE.matcher(out).replaceAll("trimsgalore_scaled(texProj0)$1");
		out = COLORS_USE.matcher(out).replaceAll("trimsgalore_layerColor(");
		// COLORS[x] -> trimsgalore_layerColor(x]: close the call where the subscript closed.
		out = out.replaceAll("trimsgalore_layerColor\\(([^\\]]*)\\]", "trimsgalore_layerColor(int($1))");
		Matcher sampler = LAST_SAMPLER.matcher(out);
		sampler.find();
		return Optional.of(out.substring(0, sampler.end()) + "\n" + LOOKUP + TIME_FUNCTION + SPEED_FUNCTION + SETTINGS_FUNCTIONS + SKY_FUNCTION + out.substring(sampler.end()));
	}

	/**
	 * Vanilla's vertex shader with the armor anchor: a second vertex attribute (the piece's own coordinates, {@code UV0})
	 * replaces the screen-projected coordinate when the strip's anchor flag (texel 32, green) is on. Empty if the source
	 * no longer has the shape it expects.
	 */
	public static Optional<String> patchVertex(String vanilla) {
		Matcher position = POSITION_IN.matcher(vanilla);
		if (!position.find() || !TEX_PROJ.matcher(vanilla).find()) {
			return Optional.empty();
		}
		String out = vanilla.substring(0, position.end())
			+ "\nlayout(location = 1) in vec2 UV0;\nuniform sampler2D " + COLORS_SAMPLER + ";" + vanilla.substring(position.end());
		Matcher proj = TEX_PROJ.matcher(out);
		proj.find();
		String anchored = proj.group() + "\n    if (texelFetch(" + COLORS_SAMPLER + ", ivec2(" + VoidedColors.TEXELS
			+ ", 0), 0).g > 0.5) {\n        texProj0 = vec4(UV0, 0.0, 1.0);\n    }";
		return Optional.of(out.substring(0, proj.start()) + anchored + out.substring(proj.end()));
	}

	/** The offscreen star pass's sampler for the shader pack's inverse ({@link VoidedPackColor#lutAtlas}). */
	public static final String PACK_LUT_SAMPLER = "Sampler3";
	private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*\\)");

	/**
	 * The offscreen star pass's fragment ({@link VoidedStarTargets}) from {@link #patch}'s output: no fog (a function-like
	 * macro ahead of {@code main} makes {@code apply_fog} return its color; the pack fogs the drawn void itself), and
	 * {@code main} wrapped so its color goes through the shader pack's inverse ({@link VoidedPackColor#glsl}). Empty
	 * unless there is exactly one {@code main}.
	 */
	public static Optional<String> patchOffscreen(String patched) {
		Matcher main = MAIN.matcher(patched);
		if (!main.find()) {
			return Optional.empty();
		}
		int start = main.start(), end = main.end();
		if (main.find()) {
			return Optional.empty();
		}
		return Optional.of(patched.substring(0, start)
			+ "uniform sampler2D " + PACK_LUT_SAMPLER + ";\n" + VoidedPackColor.glsl(PACK_LUT_SAMPLER)
			+ "\n#define apply_fog(color, spherical, cylindrical, environmentalStart, environmentalEnd, renderStart, renderEnd, fogColor) (color)\n\n"
			+ "void trimsgalore_portal()" + patched.substring(end)
			+ "\nvoid main() {\n    trimsgalore_portal();\n    fragColor = trimsgalore_packColor(fragColor.rgb);\n}\n");
	}

	/**
	 * The offscreen star pass's vertex shader (ours, no vanilla source): one triangle over the target, star coordinate =
	 * the target's uv (0-1, what vanilla's {@code projection_from_position} gives at that screen point), or with the armor
	 * anchor (strip texel 32, green) the anchored domain {@link VoidedProjection#ANCHOR_MIN} + uv *
	 * {@link VoidedProjection#ANCHOR_SPAN}. No fog distances (the fragment ignores them).
	 */
	public static String offscreenVertex() {
		return """
			#version 330
			#extension GL_ARB_separate_shader_objects : require

			uniform sampler2D %1$s;

			layout(location = 0) out vec4 texProj0;
			layout(location = 1) out float sphericalVertexDistance;
			layout(location = 2) out float cylindricalVertexDistance;

			void main() {
			    vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
			    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
			    texProj0 = vec4(uv, 0.0, 1.0);
			    if (texelFetch(%1$s, ivec2(%2$d, 0), 0).g > 0.5) {
			        texProj0.xy = %3$s + uv * %4$s;
			    }
			    sphericalVertexDistance = 0.0;
			    cylindricalVertexDistance = 0.0;
			}
			""".formatted(COLORS_SAMPLER, VoidedColors.TEXELS, glslFloat(VoidedProjection.ANCHOR_MIN), glslFloat(VoidedProjection.ANCHOR_SPAN));
	}

	private static String glslFloat(float v) {
		return Float.toString(v);
	}

	/** Vanilla's 16 layer colors (linear RGB, 48 floats) from the same source; empty if it can't be read. */
	public static Optional<float[]> vanillaColors(String vanilla) {
		Matcher constant = COLORS_CONSTANT.matcher(vanilla);
		if (!constant.find()) {
			return Optional.empty();
		}
		String body = constant.group(1).replace("vec3", " ");
		Matcher number = NUMBER.matcher(body);
		float[] out = new float[VoidedColors.LAYERS * 3];
		int n = 0;
		while (number.find()) {
			if (n == out.length) {
				return Optional.empty();
			}
			out[n++] = Float.parseFloat(number.group());
		}
		return n == out.length ? Optional.of(out) : Optional.empty();
	}
}
