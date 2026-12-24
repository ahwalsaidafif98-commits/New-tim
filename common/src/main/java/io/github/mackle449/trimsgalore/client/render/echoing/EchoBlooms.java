package io.github.mackle449.trimsgalore.client.render.echoing;

import io.github.mackle449.trimsgalore.client.render.BodyMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.IntPredicate;

/**
 * Echoing blooms (pure; ported from the workbench {@code bloomAt}, {@code soundBloom}, {@code attackBloom}): per-wearer
 * state keyed by entity id, and the bloom field over a trim texture. Client only, looks only, no packets.
 *
 * <p>A bloom is a Gaussian ring ({@link #RING_WIDTH} texels) of radius {@code age * SPEED} from an origin hashed from its
 * tick, plus a fading wake inside it, scaled by its strength and the envelope {@code 1 - age / life}, with
 * {@code life = LIFE * (0.5 + 0.5 * min(1.2, strength))}. The wearer's own steps ({@code feet}) rise from the soles
 * as a curved arch instead: distance {@code hypot(bodyX, 32 + 6 - bodyY) - 6} (+-0.5 texel jitter).
 *
 * <p>A sound within {@link #RANGE_BLOCKS} gives strength {@code 1 - 0.75 * distance / 8} (footsteps x 0.6; a crouching
 * source's steps are silent), accepted only {@link #REST_TICKS} after the last bloom. Attacks bloom at 1.3 and hits at
 * 1.15 (from the struck point, {@link #hitPoint}) regardless.
 * Every wearer also echoes faintly ({@link #PASSIVE}) every {@link #PASSIVE_EVERY} ticks in one of
 * {@link #PASSIVE_GROUPS} shared phase groups (hash of its id, 20 ticks apart), so passive echoes need no per-wearer
 * texture.
 * Render thread only.
 */
public final class EchoBlooms {
	/** Ring speed, texels per tick. */
	public static final double SPEED = 0.75;
	/** Ring Gaussian width, texels. */
	public static final double RING_WIDTH = 1.6;
	/** Life of a strength-1 bloom, ticks. */
	public static final double LIFE_TICKS = 110;
	/** The wake behind the ring fades over this many ticks after the ring passes... */
	public static final double WAKE_TICKS = 30;
	/** ...from this brightness. */
	public static final double WAKE = 0.55;
	/** Sounds within this many ticks of the last bloom are ignored. */
	public static final double REST_TICKS = 10;
	/** Sounds farther than this (blocks) are not heard. */
	public static final double RANGE_BLOCKS = 8;
	/** Strength lost at the edge of the range (8 blocks = 0.25). */
	public static final double FALLOFF = 0.75;
	/** Footstep sounds are this much quieter. */
	public static final double FOOTSTEP = 0.6;
	/** Attack strength (wider white-hot core, longer life). */
	public static final double ATTACK = 1.3;
	/** Hit strength (the wearer took damage from a source with a position). */
	public static final double HIT = 1.15;
	/** Passive echo strength (never reaches the white-hot core). */
	public static final double PASSIVE = 0.35;
	/** Passive echo period, ticks. */
	public static final int PASSIVE_EVERY = 80;
	/** Shared passive phase groups... */
	public static final int PASSIVE_GROUPS = 4;
	/** ...this many ticks apart. */
	public static final int PASSIVE_GROUP_OFFSET = 20;
	/**
	 * A trim's bloom settings (the Echoing effect's {@code bloom_speed} and {@code bloom_life}): ring speed in texels per
	 * tick and the life in ticks of a strength-1 bloom. The static methods without a {@code Timing} use {@link #DEFAULT}.
	 */
	public record Timing(double speed, double lifeTicks, int idleTicks, int bloomShade, int triggers) {
		/** The standard look: speed {@link EchoBlooms#SPEED}, life {@link EchoBlooms#LIFE_TICKS}, today's idle echo and every trigger. */
		public static final Timing DEFAULT = new Timing(SPEED, LIFE_TICKS);

		/** The longest life a style param allows (400 ticks): what wearer state is kept for, whatever a piece asks. */
		public static final Timing LONGEST = new Timing(SPEED, 400);

		public Timing {
			if (!(speed > 0) || !(lifeTicks > 0) || idleTicks < 0 || bloomShade < -1 || bloomShade > 7) {
				throw new IllegalArgumentException("need speed > 0, lifeTicks > 0, idleTicks >= 0 and bloomShade -1..7, got "
					+ speed + ", " + lifeTicks + ", " + idleTicks + ", " + bloomShade);
			}
		}

		/** Speed and life with the standard idle echo ({@link EchoBlooms#PASSIVE_EVERY}), lightest bloom color, all triggers. */
		public Timing(double speed, double lifeTicks) {
			this(speed, lifeTicks, PASSIVE_EVERY, -1, io.github.mackle449.trimsgalore.trim.StyleEffect.Echoing.ALL_TRIGGERS);
		}

		/** The timing of an effective Echoing effect. */
		public static Timing of(io.github.mackle449.trimsgalore.trim.StyleEffect.Echoing effect) {
			return new Timing(effect.bloomSpeed(), effect.bloomLife(), effect.idlePulseTicks(), effect.bloomShade(), effect.triggers());
		}

		/** True if blooms of {@code trigger} (an {@link Trigger} bit) may bloom this piece. */
		public boolean allows(int trigger) {
			return (triggers & trigger) != 0;
		}
	}

	/** Trigger bits (the Echoing effect's {@code bloom_footsteps/sounds/attacks/hurt} flags). */
	public static final class Trigger {
		public static final int FOOTSTEPS = io.github.mackle449.trimsgalore.trim.StyleEffect.Echoing.FOOTSTEPS;
		public static final int SOUNDS = io.github.mackle449.trimsgalore.trim.StyleEffect.Echoing.SOUNDS;
		public static final int ATTACKS = io.github.mackle449.trimsgalore.trim.StyleEffect.Echoing.ATTACKS;
		public static final int HURT = io.github.mackle449.trimsgalore.trim.StyleEffect.Echoing.HURT;

		private Trigger() {
		}
	}

	/** Stored blooms per wearer. */
	public static final int KEEP = 4;
	/** The arch's center sits this many model pixels below the soles. */
	public static final double FEET_DEPTH = 6;
	/** Body height in model pixels (head top 0, soles 32). */
	public static final double BODY_HEIGHT = 32;

	/**
	 * One bloom: start tick (client time), strength, whether it rises from the feet, and a fixed origin on the sheet
	 * ({@code ox, oy}, a hit point; NaN = hashed from the tick).
	 */
	public record Bloom(double tick, double strength, boolean feet, double ox, double oy, int trigger) {
		/** A bloom from a hashed origin (or the feet arch). */
		public Bloom(double tick, double strength, boolean feet) {
			this(tick, strength, feet, Double.NaN, Double.NaN);
		}

		/**
		 * A bloom whose trigger is told from its shape: a feet arch is a footstep, a fixed origin a hit (hurt), strength
		 * {@link EchoBlooms#ATTACK} an attack, anything else a sound (heard footsteps pass their trigger explicitly).
		 */
		public Bloom(double tick, double strength, boolean feet, double ox, double oy) {
			this(tick, strength, feet, ox, oy, feet ? Trigger.FOOTSTEPS : !Double.isNaN(ox) ? Trigger.HURT
				: strength == ATTACK ? Trigger.ATTACKS : Trigger.SOUNDS);
		}

		/** Equality is the bloom's look; the trigger only decides which pieces it blooms. */
		@Override
		public boolean equals(Object o) {
			return o instanceof Bloom b && Double.compare(tick, b.tick) == 0 && Double.compare(strength, b.strength) == 0
				&& feet == b.feet && Double.compare(ox, b.ox) == 0 && Double.compare(oy, b.oy) == 0;
		}

		@Override
		public int hashCode() {
			return java.util.Objects.hash(tick, strength, feet, ox, oy);
		}

		public double life() {
			return EchoBlooms.life(strength);
		}

		/** True while {@code 0 <= t - tick <= life}. */
		public boolean aliveAt(double t) {
			return aliveAt(t, Timing.DEFAULT);
		}

		/** As {@link #aliveAt(double)} with a trim's own bloom life. */
		public boolean aliveAt(double t, Timing timing) {
			double age = t - tick;
			return age >= 0 && age <= EchoBlooms.life(strength, timing);
		}
	}

	private static final class Wearer {
		private final ArrayDeque<Bloom> blooms = new ArrayDeque<>();
		private double last = Double.NEGATIVE_INFINITY;
	}

	private final Map<Integer, Wearer> wearers = new HashMap<>();

	/** A bloom's life in ticks: {@code LIFE * (0.5 + 0.5 * min(1.2, strength))}. */
	public static double life(double strength) {
		return life(strength, Timing.DEFAULT);
	}

	/** As {@link #life(double)} with a trim's own life: {@code lifeTicks * (0.5 + 0.5 * min(1.2, strength))}. */
	public static double life(double strength, Timing timing) {
		return timing.lifeTicks() * (0.5 + 0.5 * Math.min(1.2, strength));
	}

	/**
	 * The strength of a sound heard at {@code distance} blocks: {@code 1 - 0.75 * d / 8}, footsteps x 0.6; empty if out
	 * of range or a footstep whose source is crouching (sneaking is silent, like a sculk sensor).
	 */
	public static OptionalDouble soundStrength(double distance, boolean footstep, boolean sourceCrouching) {
		if (!(distance <= RANGE_BLOCKS) || footstep && sourceCrouching) {
			return OptionalDouble.empty();
		}
		double s = 1 - FALLOFF * Math.max(0, distance) / RANGE_BLOCKS;
		return OptionalDouble.of(footstep ? s * FOOTSTEP : s);
	}

	/**
	 * A heard sound (or the wearer's own step, {@code feet}): blooms unless within {@link #REST_TICKS} of the
	 * wearer's last bloom. Returns whether it was accepted. A clock that went backwards (tests) resets the rest.
	 */
	public boolean sound(int entity, double t, double strength, boolean feet) {
		return sound(entity, t, strength, feet, feet);
	}

	/** As {@link #sound(int, double, double, boolean)}; {@code footstep} marks any step (heard ones too) for the footsteps trigger. */
	public boolean sound(int entity, double t, double strength, boolean feet, boolean footstep) {
		Wearer w = wearers.get(entity);
		if (w != null && t >= w.last && t - w.last < REST_TICKS) {
			return false;
		}
		push(wearers.computeIfAbsent(entity, id -> new Wearer()), new Bloom(t, strength, feet, Double.NaN, Double.NaN,
			footstep ? Trigger.FOOTSTEPS : Trigger.SOUNDS));
		return true;
	}

	/**
	 * As {@link #sound(int, double, double, boolean, boolean)} for a sound heard from elsewhere: the bloom starts at
	 * {@code (ox, oy)} on the sheet, the face toward the sound ({@link #hitPoint}), not a hashed point.
	 */
	public boolean heard(int entity, double t, double strength, boolean footstep, double ox, double oy) {
		Wearer w = wearers.get(entity);
		if (w != null && t >= w.last && t - w.last < REST_TICKS) {
			return false;
		}
		push(wearers.computeIfAbsent(entity, id -> new Wearer()), new Bloom(t, strength, false, ox, oy,
			footstep ? Trigger.FOOTSTEPS : Trigger.SOUNDS));
		return true;
	}

	/** The wearer attacked: a strength-1.3 bloom, ignoring the rest (and starting a new one). */
	public void attack(int entity, double t) {
		push(wearers.computeIfAbsent(entity, id -> new Wearer()), new Bloom(t, ATTACK, false));
	}

	/**
	 * The wearer was hit from a source with a position: a strength-1.15 bloom from the struck point ({@code ox, oy} on
	 * the 64x32 sheet, see {@link #hitPoint}), ignoring the rest (and starting a new one).
	 */
	public void hit(int entity, double t, double ox, double oy) {
		push(wearers.computeIfAbsent(entity, id -> new Wearer()), new Bloom(t, HIT, false, ox, oy));
	}

	/** Horizontal centers (sheet x) of the right, front, left and back faces: head, body, legs. */
	private static final double[][] FACE_X = {{4, 12, 20, 28}, {18, 24, 30, 36}, {2, 6, 10, 14}};
	/** Struck faces, in {@link #FACE_X} column order. */
	public enum Face {
		RIGHT, FRONT, LEFT, BACK, TOP
	}

	/**
	 * The struck face for a source at {@code (dx, dz)} from the wearer (blocks) in its body yaw (degrees, Minecraft's:
	 * 0 faces +Z), or {@link Face#TOP} if the source is above the head ({@code dy > height}).
	 */
	public static Face hitFace(double dx, double dy, double dz, double bodyYawDegrees, double height) {
		if (dy > height) {
			return Face.TOP;
		}
		double yaw = Math.toRadians(bodyYawDegrees);
		double forward = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
		double right = -dx * Math.cos(yaw) - dz * Math.sin(yaw);
		if (Math.abs(forward) >= Math.abs(right)) {
			return forward >= 0 ? Face.FRONT : Face.BACK;
		}
		return right >= 0 ? Face.RIGHT : Face.LEFT;
	}

	/**
	 * The struck point on the 64x32 sheet for a source at {@code (dx, dy, dz)} from the wearer's feet (blocks), its body
	 * yaw and height: the face toward the source ({@link #hitFace}) at the source's height as bodyY
	 * ({@code 32 * (1 - dy / height)}, clamped 0..32), on the face's horizontal center; the bodyY table in reverse picks
	 * the part (head 0-8, body 8-20, legs 20-32). From above: the head top's center (12, 4).
	 */
	public static double[] hitPoint(double dx, double dy, double dz, double bodyYawDegrees, double height) {
		Face face = hitFace(dx, dy, dz, bodyYawDegrees, height);
		if (face == Face.TOP) {
			return new double[] {12, 4};
		}
		double by = Math.clamp(BODY_HEIGHT * (1 - dy / height), 0, BODY_HEIGHT);
		int column = face.ordinal();
		if (by < 8) {
			return new double[] {FACE_X[0][column], Math.clamp(8 + by, 8, 16)};
		}
		if (by < 20) {
			return new double[] {FACE_X[1][column], Math.clamp(12 + by, 20, 32)};
		}
		return new double[] {FACE_X[2][column], Math.clamp(by, 20, 32)};
	}

	/** Half widths (across the front) and half depths of the head, body and legs, model pixels. */
	private static final double[] HALF_WIDTH = {4, 4, 4};
	private static final double[] HALF_DEPTH = {4, 2, 2};

	/**
	 * The exact struck point for a projectile at {@code (dx, dy, dz)} from the wearer's feet (blocks): the point is put
	 * on the wearer's body box in body yaw (model pixels, {@code 32 / height} per block), and the face it is nearest
	 * (front/back/left/right of the part at its height, or the head top if above) takes it at its height (bodyY,
	 * clamped 0..32) and its offset across that face (clamped to the face). So an arrow in the left shoulder blooms from
	 * the left shoulder. Sheet orientation: a front face shows the wearer's right on its left, a back face its left;
	 * side faces run back to front toward the front face; legs: the right leg's faces, mirrored for the left leg.
	 */
	public static double[] projectileHitPoint(double dx, double dy, double dz, double bodyYawDegrees, double height) {
		double scale = BODY_HEIGHT / height;
		double yaw = Math.toRadians(bodyYawDegrees);
		double forward = (-dx * Math.sin(yaw) + dz * Math.cos(yaw)) * scale;
		double right = (-dx * Math.cos(yaw) - dz * Math.sin(yaw)) * scale;
		if (dy > height) {
			return new double[] {12 - Math.clamp(right, -4, 4), 4 + Math.clamp(forward, -4, 4)};
		}
		double by = Math.clamp(BODY_HEIGHT * (1 - dy / height), 0, BODY_HEIGHT);
		int part = by < 8 ? 0 : by < 20 ? 1 : 2;
		double across = right;
		boolean mirrored = false;
		if (part == 2) {
			// Each leg is 4 wide, centered 2 px right or left of the midline.
			mirrored = right < 0;
			across = right - (mirrored ? -2 : 2);
		}
		double halfW = part == 2 ? 2 : HALF_WIDTH[part];
		double halfD = HALF_DEPTH[part];
		boolean frontBack = Math.abs(forward) - halfD >= Math.abs(right) - HALF_WIDTH[part];
		Face face = frontBack ? (forward >= 0 ? Face.FRONT : Face.BACK) : (right >= 0 ? Face.RIGHT : Face.LEFT);
		double u = Math.clamp(across, -halfW, halfW);
		double v = Math.clamp(forward, -halfD, halfD);
		double sign = mirrored ? -1 : 1;
		double offset = switch (face) {
			case FRONT -> -u * sign;
			case BACK -> u * sign;
			case RIGHT -> v * sign;
			case LEFT -> -v * sign;
			case TOP -> 0;
		};
		if (part == 2 && mirrored && (face == Face.LEFT || face == Face.RIGHT)) {
			// The mirrored left leg shows its outer (left) side on the right-side strip and vice versa.
			face = face == Face.LEFT ? Face.RIGHT : Face.LEFT;
		}
		double cx = FACE_X[part][face.ordinal()];
		double y = switch (part) {
			case 0 -> Math.clamp(8 + by, 8, 16);
			case 1 -> Math.clamp(12 + by, 20, 32);
			default -> Math.clamp(by, 20, 32);
		};
		return new double[] {cx + offset, y};
	}

	/**
	 * Where an attacker's aim meets the wearer's bounding box (feet-relative blocks: {@code x, z} within
	 * {@code +-halfWidth}, {@code y} in {@code 0..height}): the first intersection of the ray from {@code eye} along
	 * {@code view}, or null if it misses (or the box is behind the attacker).
	 */
	public static double[] rayHit(double[] eye, double[] view, double halfWidth, double height) {
		double[] lo = {-halfWidth, 0, -halfWidth};
		double[] hi = {halfWidth, height, halfWidth};
		double near = 0;
		double far = Double.POSITIVE_INFINITY;
		for (int i = 0; i < 3; i++) {
			if (Math.abs(view[i]) < 1e-12) {
				if (eye[i] < lo[i] || eye[i] > hi[i]) {
					return null;
				}
				continue;
			}
			double t1 = (lo[i] - eye[i]) / view[i];
			double t2 = (hi[i] - eye[i]) / view[i];
			near = Math.max(near, Math.min(t1, t2));
			far = Math.min(far, Math.max(t1, t2));
			if (near > far) {
				return null;
			}
		}
		return new double[] {eye[0] + view[0] * near, eye[1] + view[1] * near, eye[2] + view[2] * near};
	}

	/**
	 * A melee hit: the attacker's aim ({@code eye}, {@code view}, feet-relative blocks) meets the wearer's box and that
	 * point is mapped like a projectile's ({@link #projectileHitPoint}); a miss falls back to the face toward the eye
	 * at its height ({@link #hitPoint}).
	 */
	public static double[] meleeHitPoint(double[] eye, double[] view, double halfWidth, double height, double bodyYawDegrees) {
		double[] p = rayHit(eye, view, halfWidth, height);
		return p != null
			? projectileHitPoint(p[0], p[1], p[2], bodyYawDegrees, height)
			: hitPoint(eye[0], eye[1], eye[2], bodyYawDegrees, height);
	}

	private static void push(Wearer w, Bloom bloom) {
		w.blooms.addLast(bloom);
		while (w.blooms.size() > KEEP) {
			w.blooms.removeFirst();
		}
		w.last = bloom.tick();
	}

	/** The passive echo group of an entity, 0..3 (hash of its id): wearers of one group echo together. */
	public static int passiveGroup(int entity) {
		return Math.min(PASSIVE_GROUPS - 1, (int) Math.floor(h01(entity, 0, 53) * PASSIVE_GROUPS));
	}

	/** A group's passive phase: {@code group * 20} ticks into the 80-tick period. */
	public static int passivePhase(int group) {
		return group * PASSIVE_GROUP_OFFSET;
	}

	/**
	 * The passive echoes of a group alive at {@code t}: every 80 ticks from its phase, each from the origin hashed from
	 * its tick (so per group and bloom index), the same for every wearer of the group.
	 */
	public static List<Bloom> passive(int group, double t) {
		return passive(group, t, Timing.DEFAULT);
	}

	/** As {@link #passive(int, double)} for a trim's own bloom life (a longer life keeps more echoes alive). */
	public static List<Bloom> passive(int group, double t, Timing timing) {
		int every = timing.idleTicks();
		if (every <= 0) {
			return List.of(); // idle pulse off
		}
		// The groups are spread evenly over the period (80 ticks: 20 apart).
		int phase = group * every / PASSIVE_GROUPS;
		long k = (long) Math.floor((t - phase) / every);
		List<Bloom> out = new ArrayList<>();
		for (int j = (int) Math.ceil(timing.lifeTicks() / every); j >= 0; j--) {
			Bloom b = new Bloom((k - j) * every + phase, PASSIVE, false);
			if (b.aliveAt(t, timing)) {
				out.add(b);
			}
		}
		return out;
	}

	/** The wearer's stored blooms (oldest first; at most {@link #KEEP}). */
	public List<Bloom> stored(int entity) {
		Wearer w = wearers.get(entity);
		return w == null ? List.of() : List.copyOf(w.blooms);
	}

	/** Everything that shapes the wearer's field at {@code t}: its live stored blooms plus its group's passive echoes. */
	public List<Bloom> blooms(int entity, double t) {
		return blooms(entity, t, Timing.DEFAULT);
	}

	/** As {@link #blooms(int, double)} for a trim's own bloom life. */
	public List<Bloom> blooms(int entity, double t, Timing timing) {
		List<Bloom> out = new ArrayList<>();
		for (Bloom b : stored(entity)) {
			if (b.aliveAt(t, timing) && timing.allows(b.trigger())) {
				out.add(b);
			}
		}
		out.addAll(passive(passiveGroup(entity), t, timing));
		return out;
	}

	/**
	 * True if a real trigger (sound, step, attack, hit) is alive at {@code t}: only then does the wearer need its own
	 * overlay texture. Passive echoes alone draw from the shared frames of the wearer's group.
	 */
	public boolean triggered(int entity, double t) {
		return triggered(entity, t, Timing.DEFAULT);
	}

	/** As {@link #triggered(int, double)} for a trim's own bloom life. */
	public boolean triggered(int entity, double t, Timing timing) {
		Wearer w = wearers.get(entity);
		if (w == null) {
			return false;
		}
		for (Bloom b : w.blooms) {
			if (b.aliveAt(t, timing) && timing.allows(b.trigger())) {
				return true;
			}
		}
		return false;
	}

	/** Wearers with stored state (for tests and pruning). */
	public int size() {
		return wearers.size();
	}

	/** Drops wearers that left ({@code present} false) or whose blooms all expired and whose rest is over. */
	public void prune(double t, IntPredicate present) {
		prune(t, present, Timing.DEFAULT);
	}

	/**
	 * As {@link #prune(double, IntPredicate)} keeping blooms for {@code timing}'s life; the client passes
	 * {@link Timing#LONGEST}, since the pieces of one wearer may each ask for another life.
	 */
	public void prune(double t, IntPredicate present, Timing timing) {
		Iterator<Map.Entry<Integer, Wearer>> it = wearers.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Wearer> e = it.next();
			Wearer w = e.getValue();
			boolean alive = w.blooms.stream().anyMatch(b -> b.aliveAt(t, timing)) || t >= w.last && t - w.last < REST_TICKS;
			if (!present.test(e.getKey()) || !alive) {
				it.remove();
			}
		}
	}

	public void clear() {
		wearers.clear();
	}

	// ---- the field ----------------------------------------------------------------------------------------------

	/** Ring radius at {@code age} ticks. */
	public static double radius(double age) {
		return radius(age, Timing.DEFAULT);
	}

	/** Ring radius at {@code age} ticks at a trim's own bloom speed. */
	public static double radius(double age, Timing timing) {
		return age * timing.speed();
	}

	/** The origin of a bloom started at {@code tick} on a {@code w x h} texture (hashed, deterministic). */
	public static double[] origin(double tick, int w, int h) {
		int s = (int) (long) Math.floor(tick);
		return new double[] {h01(s, 7, 31) * w, h01(s, 9, 37) * h};
	}

	/**
	 * One bloom's brightness at distance {@code d} (texels, or the arch distance) and {@code age}: ring plus wake, times
	 * strength and envelope; 0 outside {@code 0..life}.
	 */
	public static double contribution(double d, double age, double strength) {
		return contribution(d, age, strength, Timing.DEFAULT);
	}

	/** As {@link #contribution(double, double, double)} at a trim's own bloom speed and life. */
	public static double contribution(double d, double age, double strength, Timing timing) {
		double life = life(strength, timing);
		if (age < 0 || age > life) {
			return 0;
		}
		double r = radius(age, timing);
		double z = (d - r) / RING_WIDTH;
		double front = Math.exp(-z * z);
		double wake = d < r ? Math.max(0, 1 - (age - d / timing.speed()) / WAKE_TICKS) * WAKE : 0;
		return strength * (front + wake) * Math.max(0, 1 - age / life);
	}

	/** The bloom field (0..1, max over blooms) at texel (x, y) of a {@code w x h} texture at time {@code t}. */
	public static double field(List<Bloom> blooms, int x, int y, int w, int h, double t) {
		return field(blooms, x, y, w, h, t, Timing.DEFAULT);
	}

	/** As {@link #field(List, int, int, int, int, double)} at a trim's own bloom speed and life. */
	public static double field(List<Bloom> blooms, int x, int y, int w, int h, double t, Timing timing) {
		double a = 0;
		for (Bloom b : blooms) {
			double age = t - b.tick();
			if (age < 0 || age > life(b.strength(), timing)) {
				continue;
			}
			double d;
			if (b.feet()) {
				d = Math.hypot(BodyMap.bodyX(x, y, w), BODY_HEIGHT + FEET_DEPTH - BodyMap.bodyY(x, y, w)) - FEET_DEPTH + (h01(x, y, 61) - 0.5);
			} else {
				double[] o = Double.isNaN(b.ox()) ? origin(b.tick(), w, h) : new double[] {b.ox(), b.oy()};
				d = Math.hypot(x + 0.5 - o[0], y + 0.5 - o[1]);
			}
			a = Math.max(a, contribution(d, age, b.strength(), timing));
		}
		return Math.min(1, a);
	}

	/** The workbench integer hash to [0, 1] (32-bit wrapping arithmetic, like JS {@code Math.imul}). */
	public static double h01(int x, int y, int salt) {
		int h = x * 374761393 + y * 668265263 + salt * -2048144777;
		h = (h ^ (h >>> 13)) * 1274126177;
		h = h ^ (h >>> 16);
		return (h & 0xFFFFFFFFL) / 4294967295.0;
	}
}
