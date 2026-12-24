package io.github.mackle449.trimsgalore.client.render.voided;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Voided's colors computed once per (palette, settings, anchor): {@link VoidedColors#layerColors} then
 * {@link VoidedColors#withSettings}. The returned array is shared between callers: never write to it. Forgets
 * everything when the vanilla colors it works from are another array (a shader recompile). Pure; render thread only.
 */
final class VoidedColorMemo {
	private static final int MAX_ENTRIES = 512;

	private record Look(TrimPalette palette, StyleEffect.EndPortal settings, boolean uvAnchor) {
	}

	private final Map<Look, float[]> colors = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Look, float[]> eldest) {
			return size() > MAX_ENTRIES;
		}
	};
	private float[] from;

	float[] get(TrimPalette palette, float[] vanilla, StyleEffect.EndPortal settings, boolean uvAnchor) {
		if (vanilla != from) {
			colors.clear();
			from = vanilla;
		}
		return colors.computeIfAbsent(new Look(palette, settings, uvAnchor), look -> VoidedColors.withSettings(
			VoidedColors.layerColors(palette, vanilla, settings.brightness(), settings.nearestShade(), settings.farthestShade()),
			settings.starSpeed(), uvAnchor,
			settings.starScale(), settings.layerMin(), settings.layerMax(), settings.background()));
	}

	void clear() {
		colors.clear();
		from = null;
	}
}
