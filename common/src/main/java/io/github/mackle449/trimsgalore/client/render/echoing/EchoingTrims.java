package io.github.mackle449.trimsgalore.client.render.echoing;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.LavaAnimations;
import io.github.mackle449.trimsgalore.client.render.ShaderGlow;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.StyleSettings;
import io.github.mackle449.trimsgalore.client.render.TrimOverlays;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimResolver;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Glue for the Echoing style ({@link StyleEffect.Echoing}): cache keys for the lit base frame (the trim texture
 * itself, like magmatic) and the shared full-bright speck overlay (drawn in the twinkling overlay pass,
 * {@link TrimOverlays#wornRenderType}, with full-color frames instead of a white mask), and the worn overlay: a wearer
 * with a live trigger (sound, step, attack, hit) gets its own texture ({@link EchoBloomTextures}); one with only passive
 * echoes draws its group's shared frame ({@link CustomTrimTextureCache.EchoPassiveKey}). Armor, icons and the dust icon share
 * {@link StyleRenderer#clientTime}.
 *
 * <p>How the wearer reaches the armor render, with no new mixin: the armor's render state is the entity's
 * ({@code EquipmentLayerRenderer.renderLayers} hands it to the trim submit). Players and mannequins carry their entity
 * id ({@link AvatarRenderState#id}); for other entities (armor stands, mobs) the nearest living entity of the same type
 * at the render state's position is used. Fabric's render-state data API exists in this Fabric API but has no
 * extraction event to fill it, so it would need a mixin. Render thread only.
 */
public final class EchoingTrims {
	private static final EchoBlooms BLOOMS = new EchoBlooms();
	private static final EchoBloomTextures BLOOM_TEXTURES = new EchoBloomTextures();
	/** How far a non-player render state may sit from its entity's current position (blocks). */
	private static final double MATCH_DISTANCE = 1.0;

	private static final List<LivingEntity> WEARERS = new ArrayList<>();
	private static final Set<Integer> WEARER_IDS = new HashSet<>();
	private static final Map<WearerTiming, List<EchoBlooms.Bloom>> bloomsByEntity = new HashMap<>();
	private static double bloomsTime = Double.NaN;

	/** The entity found for each non-player render state at {@link #stateIdsTime}. */
	private static final Map<Object, OptionalInt> STATE_IDS = new IdentityHashMap<>();
	private static double stateIdsTime = Double.NaN;

	private EchoingTrims() {
	}

	/** The shared per-wearer bloom state (client). */
	public static EchoBlooms blooms() {
		return BLOOMS;
	}

	/** The effective Echoing effect of a trim (effect, special preset, params; {@link StyleSettings}), if it is one. */
	public static Optional<StyleEffect.Echoing> echoing(ResolvedTrim trim) {
		return StyleSettings.effect(trim).filter(StyleEffect.Echoing.class::isInstance).map(StyleEffect.Echoing.class::cast);
	}

	/** The Echoing effect of an optional style as the style declares it (no params), if it is one. */
	public static Optional<StyleEffect.Echoing> echoing(Optional<Holder<TrimStyle>> style) {
		return style.map(s -> s.value().effect()).filter(StyleEffect.Echoing.class::isInstance).map(StyleEffect.Echoing.class::cast);
	}

	/** True if the style is Echoing. */
	public static boolean isEchoing(Optional<Holder<TrimStyle>> style) {
		return echoing(style).isPresent();
	}

	/** The loaded animation of an Echoing effect; empty if its texture can't be loaded (the trim then draws unstyled). */
	public static Optional<EchoingAnimation> animation(StyleEffect.Echoing effect) {
		return LavaAnimations.echoing(effect.source());
	}

	/** The Echoing frame key of {@code base} now: lit base ({@code glow} false) or speck overlay. */
	public static CustomTrimTextureCache.EchoKey key(Identifier base, TrimPalette palette, EchoingAnimation animation, boolean glow) {
		return key(base, palette, animation, StyleEffect.Echoing.DEFAULT_BREATHING_SPEED, glow);
	}

	/** As above at a trim's own breathing speed (the frame, which the key carries, is where the speed shows). */
	public static CustomTrimTextureCache.EchoKey key(Identifier base, TrimPalette palette, EchoingAnimation animation, double speed,
		boolean glow) {
		return new CustomTrimTextureCache.EchoKey(base, palette, animation, animation.frameAt(StyleRenderer.clientTime(), speed), glow,
			speed);
	}

	/**
	 * The key of an Echoing trim's frame over {@code base}, or empty if the trim is not Echoing or can't draw.
	 * {@code colors} is the palette read as colors (a special trim's preset palette: the sculk's own colors).
	 */
	public static Optional<CustomTrimTextureCache.EchoKey> key(Identifier base, Optional<Holder<TrimStyle>> style,
		Optional<TrimPalette> colors, boolean glow) {
		return key(base, style, Optional.empty(), colors, glow);
	}

	/** As above for a trim with params (its breathing speed). */
	public static Optional<CustomTrimTextureCache.EchoKey> key(Identifier base, Optional<Holder<TrimStyle>> style,
		Optional<StyleParams> params, Optional<TrimPalette> colors, boolean glow) {
		return StyleSettings.effect(style, params).filter(StyleEffect.Echoing.class::isInstance).map(StyleEffect.Echoing.class::cast)
			.flatMap(effect -> animation(effect).flatMap(animation -> colors.map(p -> key(base, p, animation, effect.breathingSpeed(), glow))));
	}

	/** The lit base key of a worn Echoing trim (what the armor texture wrap swaps in). */
	public static Optional<CustomTrimTextureCache.EchoKey> wornBaseKey(ResolvedTrim trim, Identifier base, Optional<Identifier> equipmentAssetId) {
		if (!isEchoing(trim.style())) {
			return Optional.empty();
		}
		return key(base, trim.style(), trim.params(), TrimOverlays.palette(trim, equipmentAssetId), false);
	}

	/**
	 * Submits the full-bright overlay of a worn Echoing trim layer (specks plus the wearer's or its group's blooms),
	 * right after the trim's own submit; under a shader pack also the emissive pass over the blooms alone
	 * ({@link ShaderGlow}). False if the trim is not Echoing; true if it is (even when nothing could draw).
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static boolean submitWorn(OrderedSubmitNodeCollector collector, Model model, Object state, PoseStack poseStack,
		ResolvedTrim trim, Identifier baseTexture, Optional<Identifier> equipmentAssetId, int outlineColor) {
		Optional<StyleEffect.Echoing> effect = echoing(trim);
		if (effect.isEmpty()) {
			return false;
		}
		EchoBlooms.Timing timing = EchoBlooms.Timing.of(effect.get());
		Optional<EchoingAnimation> animation = animation(effect.get());
		Optional<TrimPalette> palette = animation.flatMap(a -> TrimOverlays.palette(trim, equipmentAssetId));
		if (palette.isEmpty()) {
			return true;
		}
		Minecraft minecraft = Minecraft.getInstance();
		double t = StyleRenderer.clientTime();
		double breathing = effect.get().breathingSpeed();
		int frame = animation.get().frameAt(t, breathing);
		Optional<CustomTrimTextureCache.Entry> entry = Optional.empty();
		// The blooms alone, built only when the shader-pack pass will draw them.
		ShaderGlow.Pass pass = ShaderGlow.passNow(trim);
		boolean bloomPass = pass.part() == ShaderGlow.Part.BLOOMS;
		Optional<CustomTrimTextureCache.Entry> glow = Optional.empty();
		// Reduced effects: no blooms or passive echoes, only the static speck frame below.
		OptionalInt entity = StyleRenderer.reduced() ? OptionalInt.empty() : entityId(state, t);
		if (entity.isPresent()) {
			int id = entity.getAsInt();
			if (BLOOMS.triggered(id, t, timing)) {
				// A real trigger: this wearer's own texture (its blooms plus its group's passive echo).
				List<EchoBlooms.Bloom> blooms = bloomsNow(id, t, timing);
				Optional<CustomTrimTextureCache.AlphaMask> trimAlpha =
					CustomTrimTextures.cache().trimAlpha(minecraft.getResourceManager(), baseTexture);
				CustomTrimTextureCache.TextureStore textures = CustomTrimTextureCache.TextureStore.of(minecraft.getTextureManager());
				entry = trimAlpha.map(alpha -> BLOOM_TEXTURES.texture(textures, id, baseTexture, palette.get(), animation.get(), alpha,
					frame, t, blooms, timing));
				if (bloomPass) {
					glow = trimAlpha.map(alpha -> BLOOM_TEXTURES.texture(textures, id, baseTexture, palette.get(), animation.get(), alpha,
						frame, t, blooms, timing, true));
				}
			} else {
				// Passive echoes only: the shared frame of the wearer's group, at whole ticks.
				int group = EchoBlooms.passiveGroup(id);
				long tick = (long) Math.floor(t);
				if (!EchoBlooms.passive(group, tick, timing).isEmpty()) {
					CustomTrimTextureCache.EchoPassiveKey passive = new CustomTrimTextureCache.EchoPassiveKey(
						baseTexture, palette.get(), animation.get(), animation.get().frameAt(tick, breathing), group, tick, timing, breathing);
					entry = CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), passive);
					if (bloomPass) {
						glow = CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(),
							new CustomTrimTextureCache.EchoPassiveGlowKey(passive));
					}
				}
			}
		}
		if (entry.isEmpty()) {
			entry = CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(),
				new CustomTrimTextureCache.EchoKey(baseTexture, palette.get(), animation.get(), frame, true, breathing));
		}
		entry.ifPresent(e -> collector.submitModel(model, state, poseStack, TrimOverlays.wornRenderType(e.textureLocation()),
			StyleRenderer.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, e, outlineColor));
		glow.ifPresent(g -> ShaderGlow.submit(pass, collector, model, state, poseStack, g.textureLocation(), g, 0xFFFFFF));
		return true;
	}

	/**
	 * The entity a render state was extracted from: a player's or mannequin's id, else the nearest living entity of the
	 * state's type within {@link #MATCH_DISTANCE} of its position: one of the tick's {@link #wearers} if one is there
	 * (no level query), else any (a wearer that appeared since the tick). Memoized per state for one moment.
	 */
	public static OptionalInt entityId(Object state, double t) {
		if (state instanceof AvatarRenderState avatar) {
			return OptionalInt.of(avatar.id);
		}
		if (t != stateIdsTime) {
			STATE_IDS.clear();
			stateIdsTime = t;
		}
		return STATE_IDS.computeIfAbsent(state, EchoingTrims::findEntity);
	}

	private static OptionalInt findEntity(Object state) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!(state instanceof EntityRenderState render) || minecraft.level == null) {
			return OptionalInt.empty();
		}
		AABB box = new AABB(render.x, render.y, render.z, render.x, render.y, render.z).inflate(MATCH_DISTANCE);
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (LivingEntity wearer : WEARERS) {
			if (wearer.getType() == render.entityType && !wearer.isRemoved() && wearer.level() == minecraft.level
				&& wearer.getBoundingBox().intersects(box)) {
				double distance = wearer.distanceToSqr(render.x, render.y, render.z);
				if (distance < bestDistance) {
					best = wearer;
					bestDistance = distance;
				}
			}
		}
		if (best != null) {
			return OptionalInt.of(best.getId());
		}
		return minecraft.level.getEntitiesOfClass(LivingEntity.class, box, e -> e.getType() == render.entityType).stream()
			.min(Comparator.comparingDouble(e -> e.distanceToSqr(render.x, render.y, render.z)))
			.map(e -> OptionalInt.of(e.getId())).orElse(OptionalInt.empty());
	}

	/** The armor slots {@link #wears} checks (shared: it runs for every rendered entity each tick). */
	private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** True if the entity wears any armor piece with an Echoing trim. */
	public static boolean wears(LivingEntity entity) {
		for (EquipmentSlot slot : ARMOR_SLOTS) {
			ItemStack stack = entity.getItemBySlot(slot);
			if (!stack.isEmpty() && TrimResolver.resolve(stack).map(t -> isEchoing(t.style())).orElse(false)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The wearer's blooms at {@code t} (stored plus its group's passive echo), built once per wearer per frame: every
	 * armor piece of the wearer shares the list.
	 */
	private static List<EchoBlooms.Bloom> bloomsNow(int entity, double t, EchoBlooms.Timing timing) {
		if (t != bloomsTime) {
			bloomsByEntity.clear();
			bloomsTime = t;
		}
		return bloomsByEntity.computeIfAbsent(new WearerTiming(entity, timing), key -> BLOOMS.blooms(entity, t, timing));
	}

	/** Pieces of one wearer with different bloom settings each see their own list. */
	private record WearerTiming(int entity, EchoBlooms.Timing timing) {
	}

	/** Echoing wearers in the level, refreshed each client tick (sounds and hits check only these). */
	public static List<LivingEntity> wearers() {
		return WEARERS;
	}

	/** True if the entity wore Echoing armor at the last client tick. */
	public static boolean isWearer(LivingEntity entity) {
		return WEARER_IDS.contains(entity.getId());
	}

	/** Client tick: refreshes the wearer set, forgets wearers that left or stopped blooming and releases their textures. */
	public static void tick(Minecraft minecraft) {
		if (minecraft.level == null) {
			reset(minecraft);
			return;
		}
		if (StyleRenderer.reduced()) {
			// Reduced effects: no blooms, so no wearer scan; an empty wearer set stops sounds and hits at their first check.
			if (!WEARERS.isEmpty() || bloomTextureCount() > 0) {
				reset(minecraft);
			}
			return;
		}
		WEARERS.clear();
		WEARER_IDS.clear();
		for (Entity e : minecraft.level.entitiesForRendering()) {
			if (e instanceof LivingEntity living && wears(living)) {
				WEARERS.add(living);
				WEARER_IDS.add(living.getId());
			}
		}
		double t = StyleRenderer.clientTime();
		BLOOMS.prune(t, id -> minecraft.level.getEntity(id) != null, EchoBlooms.Timing.LONGEST);
		// Kept for the longest bloom life a piece may ask for; each piece repaints its own slot when drawn.
		BLOOM_TEXTURES.prune(t, id -> minecraft.level.getEntity(id) != null && BLOOMS.triggered(id, t, EchoBlooms.Timing.LONGEST));
	}

	/** Drops all bloom state and per-wearer textures (disconnect, resource reload). */
	public static void reset(Minecraft minecraft) {
		BLOOMS.clear();
		BLOOM_TEXTURES.clear();
		WEARERS.clear();
		WEARER_IDS.clear();
		bloomsByEntity.clear();
		STATE_IDS.clear();
	}

	/** End of a client tick, between frames: closes the per-wearer textures dropped since the last one. */
	public static void releaseRetired(Minecraft minecraft) {
		BLOOM_TEXTURES.releaseRetired(CustomTrimTextureCache.TextureStore.of(minecraft.getTextureManager()));
	}

	/** Live per-wearer overlay textures (for tests). */
	public static int bloomTextureCount() {
		return BLOOM_TEXTURES.size();
	}
}
