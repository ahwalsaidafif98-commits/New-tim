package io.github.mackle449.trimsgalore.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoBlooms;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingAnimation;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingShading;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.slime.SlimeShading;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.palette.Palette;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * LRU cache of runtime trim textures: custom ({@code PaletteSource.Colors}) palettes, dust icons and every animated
 * style ({@link PulseKey}, {@link OverlayKey}, {@link LavaKey}, {@link EchoKey}, {@link EchoPassiveKey},
 * {@link SlimeKey}; under a shader pack also the pass masks {@link LavaGlowKey} and {@link EchoPassiveGlowKey}). Vanilla's {@link PalettedTextureManager} only knows resource-pack palettes and never frees atlas
 * slots, so each gets a {@link DynamicTexture}, retired on eviction or {@link #clear()} and released by the next
 * {@link #releaseRetired()}: a draw submitted earlier in the frame still names its id, so a texture is never closed,
 * nor its id reused, until the frame is over.
 *
 * <p>An animated style never gets a texture per step: every step of one stream ({@link TextureKey#stream()}) shares
 * one texture, repainted in place when another step is asked for. A stream holds everything that decides which step is
 * shown at a moment, so two draws of one frame never ask one texture for different pictures. Steady animation
 * therefore creates no textures.
 *
 * <p>Bounded in bytes ({@code width * height * 4} per texture, {@link #DEFAULT_MAX_BYTES} in total). Overlay frames
 * are white with alpha = the mask's intensity unless the mask carries its own colors.
 *
 * <p>Each base texture is read and decoded once ({@link TrimBase}), each base palette too, until {@link #clear()}. A
 * failed read or build is retried after {@link LruCache#RETRY_NANOS} and logged once per base texture until
 * {@link #clear()}.
 *
 * <p>Render thread only. Base image/palette are resolved the way vanilla does: the base texture at
 * {@code textures/<id>.png} with its {@code .mcmeta} palette section naming the base palette under
 * {@code textures/palettes/}. Textures without that section (the item-icon trims, which vanilla palettes via
 * the items atlas {@code paletted_permutations} source keyed on {@code trim_base}) use
 * {@link ArmorTrimTextures#BASE_PALETTE}.
 *
 * <p>Texture ids come from a bounded {@link IdPool} and are reused once released (see {@link IdPool} for why).
 * Render types resolve their texture by id at draw time, so a reused id simply shows the new texture.
 */
public final class CustomTrimTextureCache {
	/** Total texture memory the cache keeps: 32 MiB. */
	public static final long DEFAULT_MAX_BYTES = 32L << 20;

	/** What a cached texture is: a trim (base palette remapped) or a trimming-dust icon (shades ranked onto the palette). */
	public enum Kind {
		TRIM, DUST_ICON
	}

	/** Anything the cache can build a texture for; every key names the base texture it is derived from. */
	public sealed interface TextureKey permits Key, PulseKey, OverlayKey, LavaKey, LavaGlowKey, EchoKey, EchoPassiveKey,
		EchoPassiveGlowKey, SlimeKey {
		Identifier baseTexture();

		/**
		 * The key this one's texture is cached under: this key without what changes from step to step. Keys of one stream
		 * share one texture, which holds the picture of the key asked for last. A static key is its own stream.
		 */
		default TextureKey stream() {
			return this;
		}
	}

	public record Key(Identifier baseTexture, TrimPalette palette, Kind kind) implements TextureKey {
		public Key(Identifier baseTexture, TrimPalette palette) {
			this(baseTexture, palette, Kind.TRIM);
		}
	}

	/**
	 * A pulsing trim (or dust icon) now: {@code baseTexture} in {@code palette}, which {@code effect} made from
	 * {@code source} at this moment. One stream per (base, source, effect, kind).
	 */
	public record PulseKey(Identifier baseTexture, TrimPalette source, StyleEffect.Pulsing effect, Kind kind, TrimPalette palette)
		implements TextureKey {
		@Override
		public PulseKey stream() {
			return new PulseKey(baseTexture, source, effect, kind, source);
		}
	}

	/**
	 * One overlay frame over {@code baseTexture}: white, alpha = {@code mask}'s intensity for {@code frame} over
	 * the base's trim pixels. Keyed by the mask's own equality (value equality for records, as {@code TwinklingMask}).
	 * {@code frame} is a step that grows without bound.
	 */
	public record OverlayKey(Identifier baseTexture, OverlayMask mask, long frame) implements TextureKey {
		@Override
		public OverlayKey stream() {
			return new OverlayKey(baseTexture, mask, 0);
		}
	}

	/**
	 * One frame of a magmatic or gateway trim: {@code baseTexture} (its alpha says which pixels are trim) recolored from
	 * the animation by {@link LavaShading#recolor} over {@code range}. Keyed by the animation instance (one per source per
	 * reload). {@code speed} and {@code smoothing} are what picked the frame: trims at another pace are another stream.
	 */
	public record LavaKey(Identifier baseTexture, TrimPalette palette, LavaShading.Range range, LavaAnimation animation, int frame,
		float speed, boolean smoothing) implements TextureKey {
		/** At vanilla's pace with cross-fading. */
		public LavaKey(Identifier baseTexture, TrimPalette palette, LavaShading.Range range, LavaAnimation animation, int frame) {
			this(baseTexture, palette, range, animation, frame, 1f, true);
		}

		@Override
		public LavaKey stream() {
			return new LavaKey(baseTexture, palette, range, animation, 0, speed, smoothing);
		}
	}

	/** The hot spots of one lava frame, for the shader-pack pass ({@link LavaShading#hotSpots} of {@code lava}'s picture). */
	public record LavaGlowKey(LavaKey lava) implements TextureKey {
		@Override
		public Identifier baseTexture() {
			return lava.baseTexture();
		}

		@Override
		public LavaGlowKey stream() {
			return new LavaGlowKey(lava.stream());
		}
	}

	/**
	 * One frame of an Echoing trim over {@code baseTexture}'s trim pixels: the lit base ({@code glow} false: the sculk
	 * ranks mapped onto {@code palette}, base alpha kept) or the shared full-bright speck overlay ({@code glow} true:
	 * color and alpha from {@link EchoingShading#overlay} with no bloom). Special trims pass the sculk's own palette.
	 * {@code speed} is the breathing speed that picked the frame.
	 */
	public record EchoKey(Identifier baseTexture, TrimPalette palette, EchoingAnimation animation, int frame, boolean glow,
		double speed) implements TextureKey {
		/** At the standard breathing speed. */
		public EchoKey(Identifier baseTexture, TrimPalette palette, EchoingAnimation animation, int frame, boolean glow) {
			this(baseTexture, palette, animation, frame, glow, StyleEffect.Echoing.DEFAULT_BREATHING_SPEED);
		}

		@Override
		public EchoKey stream() {
			return new EchoKey(baseTexture, palette, animation, 0, glow, speed);
		}
	}

	/**
	 * The shared Echoing overlay of one passive echo group ({@code group} 0..3) at whole tick {@code tick}: specks plus
	 * the group's passive echoes, for every wearer of that group with no trigger of its own. {@code frame} is the sculk
	 * frame at that tick, at breathing speed {@code speed}.
	 */
	public record EchoPassiveKey(Identifier baseTexture, TrimPalette palette, EchoingAnimation animation, int frame, int group, long tick,
		EchoBlooms.Timing timing, double speed) implements TextureKey {
		/** At the standard breathing speed. */
		public EchoPassiveKey(Identifier baseTexture, TrimPalette palette, EchoingAnimation animation, int frame, int group, long tick,
			EchoBlooms.Timing timing) {
			this(baseTexture, palette, animation, frame, group, tick, timing, StyleEffect.Echoing.DEFAULT_BREATHING_SPEED);
		}

		@Override
		public EchoPassiveKey stream() {
			return new EchoPassiveKey(baseTexture, palette, animation, 0, group, 0, timing, speed);
		}
	}

	/** The echoes alone of one passive group frame, for the shader-pack pass ({@link EchoingShading#paintBloomGlow}). */
	public record EchoPassiveGlowKey(EchoPassiveKey echo) implements TextureKey {
		@Override
		public Identifier baseTexture() {
			return echo.baseTexture();
		}

		@Override
		public EchoPassiveGlowKey stream() {
			return new EchoPassiveGlowKey(echo.stream());
		}
	}

	/**
	 * One frame of a Slime trim: {@code baseTexture} (a trim texture, or the dust icon with {@code kind} DUST_ICON)
	 * recolored by {@link SlimeShading#paint} at the tick step {@code phase} (0..period-1) with {@code palette}
	 * (a special trim's preset palette and settings). The effect's numbers are part of the key.
	 */
	public record SlimeKey(Identifier baseTexture, TrimPalette palette, StyleEffect.Slime effect, int phase, Kind kind)
		implements TextureKey {
		@Override
		public SlimeKey stream() {
			return new SlimeKey(baseTexture, palette, effect, 0, kind);
		}
	}

	/** Decoded base textures kept (a few KiB each). */
	private static final int MAX_BASES = 256;
	/** Decoded base palettes kept. */
	private static final int MAX_BASE_PALETTES = 64;

	/** A base texture's per-pixel alpha (row-major); 0 = not trim. */
	public record AlphaMask(int width, int height, int[] alpha) {
	}

	/**
	 * Full-texture handle (identity UVs): what step 3's mixin returns where vanilla returns a Handle.
	 * The backing texture is released soon after the entry is evicted or the cache is cleared, so never retain
	 * an Entry across frames or resource reloads; call {@link CustomTrimTextureCache#getOrBuild} each time.
	 */
	public record Entry(Identifier textureLocation, long bytes) implements PalettedTextureManager.Handle {
		@Override
		public float getU(float u) {
			return u;
		}

		@Override
		public float getV(float v) {
			return v;
		}
	}

	/** The GPU side of the cache: registers, repaints and closes its textures. */
	public interface TextureStore {
		/** Registers a new texture holding {@code image}, which it owns from now on (and closes if this throws). */
		void create(Identifier id, NativeImage image);

		/** Rewrites a registered texture in place with row-major ARGB {@code pixels} of its own size and uploads it. */
		void update(Identifier id, int[] pixels);

		/** Unregisters and closes a texture. */
		void release(Identifier id);

		/** The store backed by the game's texture manager. */
		static TextureStore of(TextureManager textureManager) {
			return new TextureStore() {
				@Override
				public void create(Identifier id, NativeImage image) {
					DynamicTexture texture;
					try {
						texture = new DynamicTexture(id::toString, image);
					} catch (RuntimeException e) {
						image.close();
						throw e;
					}
					try {
						textureManager.register(id, texture);
					} catch (RuntimeException e) {
						texture.close();
						throw e;
					}
				}

				@Override
				public void update(Identifier id, int[] pixels) {
					DynamicTexture texture = (DynamicTexture) textureManager.getTexture(id);
					NativeImage image = texture.getPixels();
					int width = image.getWidth();
					for (int i = 0; i < pixels.length; i++) {
						image.setPixel(i % width, i / width, pixels[i]);
					}
					texture.upload();
				}

				@Override
				public void release(Identifier id) {
					textureManager.release(id);
				}
			};
		}
	}

	private final TextureStore textures;
	private final LruCache<TextureKey, Entry> cache;
	/** Decoded base textures; a failed read is retried like a build. */
	private final LruCache<Identifier, TrimBase> bases;
	private final LruCache<Identifier, Palette> basePalettes;
	/** The key whose picture each texture holds now, by texture id. */
	private final Map<Identifier, TextureKey> painted = new HashMap<>();
	/** Each texture's shape now (what item quads depend on), by texture id. */
	private final Map<Identifier, TrimShape> shapes = new HashMap<>();
	/** Entries dropped from the cache whose textures and ids wait for {@link #releaseRetired()}. */
	private final List<Entry> retired = new ArrayList<>();
	/** Base textures whose failure has been logged. */
	private final Set<Identifier> loggedFailures = new HashSet<>();
	private long textureBuilds;
	private long textureRepaints;
	private long failureLogs;
	private final IdPool ids = new IdPool();
	private final Map<Identifier, Integer> slots = new HashMap<>();
	private final List<Consumer<Identifier>> releaseListeners = new ArrayList<>();

	public CustomTrimTextureCache(TextureManager textureManager, long maxBytes) {
		this(TextureStore.of(textureManager), maxBytes, System::nanoTime);
	}

	/** A cache over any texture store; failed builds retry {@link LruCache#RETRY_NANOS} of {@code clock} later. */
	public CustomTrimTextureCache(TextureStore textures, long maxBytes, LongSupplier clock) {
		this.textures = textures;
		this.cache = new LruCache<>(maxBytes, Entry::bytes, this::retire, clock, LruCache.RETRY_NANOS);
		this.bases = new LruCache<>(MAX_BASES, b -> 1L, b -> { }, clock, LruCache.RETRY_NANOS);
		this.basePalettes = new LruCache<>(MAX_BASE_PALETTES, p -> 1L, p -> { }, clock, LruCache.RETRY_NANOS);
	}

	public CustomTrimTextureCache(TextureManager textureManager) {
		this(textureManager, DEFAULT_MAX_BYTES);
	}

	/**
	 * Returns the cached entry, building it on first use; empty if the base texture/palette can't be loaded
	 * (tried again after {@link LruCache#RETRY_NANOS}). A later eviction or {@link #clear()} retires the entry and its
	 * texture closes at the end of that tick: use it immediately and do not keep it across frames or reloads.
	 */
	public Optional<Entry> getOrBuild(ResourceManager resources, Identifier baseTexture, TrimPalette palette) {
		return getOrBuild(resources, new Key(baseTexture, palette));
	}

	/**
	 * As {@link #getOrBuild(ResourceManager, Identifier, TrimPalette)} for an explicit key. An animated key gets its
	 * stream's texture, which holds this key's picture until another key of the stream is asked for.
	 */
	public Optional<Entry> getOrBuild(ResourceManager resources, TextureKey key) {
		Entry entry = cache.getOrCreate(key.stream(), stream -> build(resources, key));
		if (entry != null) {
			repaint(resources, entry.textureLocation(), key);
		}
		return Optional.ofNullable(entry);
	}

	/**
	 * Rewrites a stream's texture in place if it holds another key's picture. A failed repaint keeps the old picture
	 * and is not tried again before the next step.
	 */
	private void repaint(ResourceManager resources, Identifier id, TextureKey wanted) {
		TextureKey shown = painted.get(id);
		if (shown == null || shown.equals(wanted)) {
			return;
		}
		painted.put(id, wanted);
		TrimBase base = base(resources, wanted.baseTexture());
		if (base == null) {
			return;
		}
		try {
			int[] pixels = pixels(resources, base, wanted);
			if (pixels != null) {
				textures.update(id, pixels);
				shapes.put(id, TrimShape.of(base.width, base.height, pixels));
				textureRepaints++;
			}
		} catch (RuntimeException e) {
			logFailure(wanted.baseTexture(), e);
		}
	}

	/** The base texture's alpha channel (memoized); empty if it can't be read (tried again later). */
	public Optional<AlphaMask> trimAlpha(ResourceManager resources, Identifier baseTexture) {
		return Optional.ofNullable(base(resources, baseTexture)).map(TrimBase::alpha);
	}

	/** The shape of the picture a live texture holds now. */
	public Optional<TrimShape> shape(Identifier textureId) {
		return Optional.ofNullable(shapes.get(textureId));
	}

	/** Called with an entry's texture id after its texture is released ({@link #releaseRetired()}). */
	public void addReleaseListener(Consumer<Identifier> listener) {
		releaseListeners.add(listener);
	}

	public int size() {
		return cache.size();
	}

	/** Bytes of texture memory held now ({@code width * height * 4} per texture); at most {@link #maxBytes()}. */
	public long bytes() {
		return cache.weight();
	}

	public long maxBytes() {
		return cache.maxWeight();
	}

	/** Texture ids currently handed out: one per live entry, plus retired ones until {@link #releaseRetired()}. */
	public int liveTextureIds() {
		return ids.inUse();
	}

	/** Textures built since the cache was made (in-place repaints are not builds). */
	public long textureBuilds() {
		return textureBuilds;
	}

	/** In-place repaints since the cache was made. */
	public long textureRepaints() {
		return textureRepaints;
	}

	/** Failures logged as errors since the cache was made. */
	long failureLogs() {
		return failureLogs;
	}

	/** Retires every texture and forgets the decoded bases (called on resource reload). */
	public void clear() {
		cache.clear();
		bases.clear();
		basePalettes.clear();
		loggedFailures.clear();
	}

	private void retire(Entry entry) {
		painted.remove(entry.textureLocation());
		retired.add(entry);
	}

	/**
	 * Closes the textures retired since the last call and frees their ids. Only call between frames (the client calls it
	 * at the end of each tick): submits made this frame may still draw a retired id.
	 */
	public void releaseRetired() {
		for (Entry entry : retired) {
			Identifier id = entry.textureLocation();
			textures.release(id);
			shapes.remove(id);
			Integer slot = slots.remove(id);
			if (slot != null) {
				ids.release(slot);
			}
			for (Consumer<Identifier> listener : releaseListeners) {
				listener.accept(id);
			}
		}
		retired.clear();
	}

	/** Logged once per base texture until {@link #clear()}; later failures of the same base are silent. */
	private void logFailure(Identifier baseTexture, Exception e) {
		if (loggedFailures.add(baseTexture)) {
			failureLogs++;
			TrimsGalore.LOGGER.error("Failed to build custom trim texture for {}", file(baseTexture), e);
		}
	}

	private static Identifier file(Identifier baseTexture) {
		return baseTexture.withPath(p -> "textures/" + p + ".png");
	}

	/** The decoded base, or null if it can't be read (logged once, tried again later). */
	private TrimBase base(ResourceManager resources, Identifier baseTexture) {
		return bases.getOrCreate(baseTexture, id -> {
			try {
				return TrimBase.load(resources, id);
			} catch (IOException | RuntimeException e) {
				logFailure(id, e);
				return null;
			}
		});
	}

	/** The base palette {@code base} is drawn in, or null if it can't be read (logged once, tried again later). */
	private Palette basePalette(ResourceManager resources, Identifier baseTexture, TrimBase base) {
		return basePalettes.getOrCreate(base.basePalette, id -> {
			try {
				return Palette.load(resources.getResourceOrThrow(Palette.ID_CONVERTER.idToFile(id)));
			} catch (IOException | RuntimeException e) {
				logFailure(baseTexture, e);
				return null;
			}
		});
	}

	/** The picture of {@code key} over its base (row-major ARGB); null if the base palette can't be read. */
	private int[] pixels(ResourceManager resources, TrimBase base, TextureKey key) {
		return switch (key) {
			case Key k -> paletted(resources, k.baseTexture(), base, k.palette(), k.kind());
			case PulseKey k -> paletted(resources, k.baseTexture(), base, k.palette(), k.kind());
			case OverlayKey k -> overlayPixels(resources, base, k);
			case LavaKey k -> lavaPixels(base, k);
			case LavaGlowKey k -> LavaShading.hotSpots(lavaPixels(base, k.lava()), base.width, base.height, k.lava().animation(),
				k.lava().frame());
			case EchoKey k -> echoPixels(base, k);
			case EchoPassiveKey k -> echoPassivePixels(base, k);
			case EchoPassiveGlowKey k -> echoPassiveGlowPixels(base, k.echo());
			case SlimeKey k -> slimePixels(resources, base, k);
		};
	}

	/** A trim or dust icon: the base recolored with the palette. */
	private int[] paletted(ResourceManager resources, Identifier baseTexture, TrimBase base, TrimPalette palette, Kind kind) {
		if (kind == Kind.DUST_ICON && !base.generated) {
			return base.dustRemap(palette);
		}
		Palette from = basePalette(resources, baseTexture, base);
		return from == null ? null : base.remap(from, palette);
	}

	/** White (or the mask's own colors) pixels with alpha = the mask's intensity for one frame (only trim pixels can be non-zero). */
	private int[] overlayPixels(ResourceManager resources, TrimBase base, OverlayKey key) {
		OverlayMask mask = key.mask();
		int[] trim = base.alpha().alpha();
		int[] alpha = new int[trim.length];
		mask.fill(key.frame(), base.width, base.height, trim, alpha);
		int[] rgb = new int[alpha.length];
		java.util.Arrays.fill(rgb, 0xFFFFFF);
		if (mask.needsShadeIndices()) {
			int[] shades = shadeIndices(resources, key.baseTexture(), base);
			if (shades == null) {
				return null;
			}
			mask.fillColors(key.frame(), base.width, base.height, shades, rgb);
		} else if (mask.colored()) {
			mask.fillColors(key.frame(), base.width, base.height, rgb);
		}
		int[] out = new int[alpha.length];
		for (int i = 0; i < out.length; i++) {
			int a = trim[i] == 0 ? 0 : Math.clamp(alpha[i], 0, 255);
			out[i] = (a << 24) | (rgb[i] & 0xFFFFFF);
		}
		return out;
	}

	/**
	 * Each texel's own palette shade (0-7, row-major) of a trim base texture: the base mapped to a palette whose shade i is
	 * the color {@code 0xFF0000 + i}, so the shade is the blue channel (a texel outside the base palette reads shade 0).
	 */
	private int[] shadeIndices(ResourceManager resources, Identifier baseTexture, TrimBase base) {
		if (base.ownShades != null) {
			return base.ownShades;
		}
		int[] marks = new int[TrimPalette.SIZE];
		// The dust icon is not drawn in a key palette: its shades are luminance ranks (the DUST_ICON remap).
		Kind kind = DustIcons.SOURCE_TEXTURE.equals(baseTexture) ? Kind.DUST_ICON : Kind.TRIM;
		for (int i = 0; i < marks.length; i++) {
			marks[i] = 0xFF000000 | 0xFF0000 | i;
		}
		int[] marked = paletted(resources, baseTexture, base, TrimPalette.of(marks), kind);
		if (marked == null) {
			return null;
		}
		int[] out = new int[marked.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = (marked[i] & 0xFFFF00) == 0xFF0000 ? marked[i] & 0xFF : 0;
		}
		base.ownShades = out;
		return out;
	}

	/** A magmatic frame: the base alpha (the trim pixels) recolored from the lava animation. */
	private static int[] lavaPixels(TrimBase base, LavaKey key) {
		int[] trim = base.alpha().alpha();
		int[] argb = new int[trim.length];
		for (int i = 0; i < argb.length; i++) {
			argb[i] = trim[i] << 24;
		}
		return LavaShading.recolor(argb, base.width, base.height, key.palette(), key.range(), key.animation(), key.frame());
	}

	/** An Echoing frame (lit base or speck overlay) over the base alpha. */
	private static int[] echoPixels(TrimBase base, EchoKey key) {
		EchoingShading.Shades shades = EchoingShading.shades(key.palette());
		int[] trim = base.alpha().alpha();
		return key.glow()
			? EchoingShading.paintOverlay(trim, base.width, base.height, shades, key.animation(), key.frame(), null)
			: EchoingShading.paintBase(trim, base.width, base.height, shades, key.animation(), key.frame());
	}

	/** A passive group frame: specks plus that group's passive echoes at the key's tick. */
	private static int[] echoPassivePixels(TrimBase base, EchoPassiveKey key) {
		int w = base.width;
		int h = base.height;
		List<EchoBlooms.Bloom> passive = EchoBlooms.passive(key.group(), key.tick(), key.timing());
		return EchoingShading.paintOverlay(base.alpha().alpha(), w, h, EchoingShading.shades(key.palette()), key.animation(), key.frame(),
			(x, y) -> EchoBlooms.field(passive, x, y, w, h, key.tick(), key.timing()), key.timing().bloomShade());
	}

	/** That group's passive echoes alone, as {@link #echoPassivePixels} blooms them. */
	private static int[] echoPassiveGlowPixels(TrimBase base, EchoPassiveKey key) {
		int w = base.width;
		int h = base.height;
		List<EchoBlooms.Bloom> passive = EchoBlooms.passive(key.group(), key.tick(), key.timing());
		return EchoingShading.paintBloomGlow(base.alpha().alpha(), w, h, EchoingShading.shades(key.palette()), key.animation(),
			key.frame(), (x, y) -> EchoBlooms.field(passive, x, y, w, h, key.tick(), key.timing()), key.timing().bloomShade());
	}

	/** A Slime frame: each texel's own shade (base palette index, or dust-icon rank) mixed into the scrolling gradient. */
	private int[] slimePixels(ResourceManager resources, TrimBase base, SlimeKey key) {
		int[] shades;
		if (key.kind() == Kind.DUST_ICON) {
			shades = base.dustShades();
		} else {
			Palette from = basePalette(resources, key.baseTexture(), base);
			if (from == null) {
				return null;
			}
			shades = base.trimShades(from);
		}
		return SlimeShading.paint(base.argb, shades, base.width, base.height, key.palette(), key.effect(), key.phase());
	}

	/** A new image holding row-major ARGB {@code pixels}. */
	public static NativeImage image(int width, int height, int[] pixels) {
		NativeImage image = new NativeImage(width, height, false);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				image.setPixel(x, y, pixels[y * width + x]);
			}
		}
		return image;
	}

	private Entry build(ResourceManager resources, TextureKey textureKey) {
		TrimBase base = base(resources, textureKey.baseTexture());
		if (base == null) {
			return null;
		}
		try {
			int[] pixels = pixels(resources, base, textureKey);
			if (pixels == null) {
				return null;
			}
			NativeImage mapped = image(base.width, base.height, pixels);
			long bytes = (long) base.width * base.height * 4;
			int slot = ids.acquire();
			Identifier id = TrimsGalore.id("custom_trim/" + slot);
			try {
				textures.create(id, mapped); // ownership of the image passes to the store
			} catch (RuntimeException e) {
				ids.release(slot);
				throw e;
			}
			slots.put(id, slot);
			painted.put(id, textureKey);
			shapes.put(id, TrimShape.of(base.width, base.height, pixels));
			textureBuilds++;
			return new Entry(id, bytes);
		} catch (RuntimeException e) {
			logFailure(textureKey.baseTexture(), e);
			return null;
		}
	}
}
