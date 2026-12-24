package io.github.mackle449.trimsgalore.client.render.echoing;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Echoing bloom math and per-wearer state (constants and tables from workbench v47/v48). */
class EchoBloomsTest {
	@Test
	void ringRadiusGrowsAtSpeedAndPeaksThere() {
		assertEquals(6.0, EchoBlooms.radius(8), 1e-9);
		double age = 8;
		double peak = EchoBlooms.contribution(6.0, age, 1);
		assertTrue(peak > EchoBlooms.contribution(9.0, age, 1), "outside the ring is darker");
		for (double d = 6.5; d <= 20; d += 0.5) {
			assertTrue(EchoBlooms.contribution(d, age, 1) < peak, "d=" + d);
		}
		// Envelope: dead after its life.
		assertEquals(110, EchoBlooms.life(1), 1e-9);
		assertEquals(121, EchoBlooms.life(1.3), 1e-9);
		assertEquals(0, EchoBlooms.contribution(EchoBlooms.radius(111), 111, 1));
	}

	@Test
	void fieldIsBrightestOnTheRingAroundItsOrigin() {
		double t0 = 1000;
		double[] o = EchoBlooms.origin(t0, 64, 32);
		assertArrayEquals(o, EchoBlooms.origin(t0, 64, 32), "hashed origin is deterministic");
		assertTrue(o[0] >= 0 && o[0] <= 64 && o[1] >= 0 && o[1] <= 32);
		assertFalse(java.util.Arrays.equals(o, EchoBlooms.origin(t0 + 1, 64, 32)), "each tick its own origin");
		// A bloom from (30, 16): at age 4 (radius 3) texel 32 (center 32.5, d = 2.5) is on the ring, 40 is not, 30 is in the wake.
		List<EchoBlooms.Bloom> one = List.of(new EchoBlooms.Bloom(t0, 1, false, 30, 16));
		double on = EchoBlooms.field(one, 32, 15, 64, 32, t0 + 4);
		assertTrue(on > 0.6, "ring " + on);
		assertTrue(EchoBlooms.field(one, 40, 15, 64, 32, t0 + 4) < 0.01);
		assertEquals(0, EchoBlooms.field(one, 32, 15, 64, 32, t0 - 1), "not started");
	}

	@Test
	void restRejectsWithinTenTicksAndAttackBypassesIt() {
		EchoBlooms blooms = new EchoBlooms();
		assertTrue(blooms.sound(7, 100, 1, false));
		assertFalse(blooms.sound(7, 105, 1, false));
		assertFalse(blooms.sound(7, 109.9, 1, false));
		assertTrue(blooms.sound(7, 110, 1, false));
		blooms.attack(7, 112);
		assertEquals(EchoBlooms.ATTACK, blooms.stored(7).getLast().strength());
		assertFalse(blooms.sound(7, 115, 1, false), "an attack starts a rest too");
		// Other wearers rest independently.
		assertTrue(blooms.sound(8, 115, 1, false));
		// At most 4 kept.
		blooms.attack(7, 113);
		blooms.attack(7, 114);
		assertEquals(EchoBlooms.KEEP, blooms.stored(7).size());
	}

	@Test
	void soundStrengthFallsOffAndCrouchingStepsAreSilent() {
		assertEquals(1.0, EchoBlooms.soundStrength(0, false, false).getAsDouble(), 1e-9);
		assertEquals(0.625, EchoBlooms.soundStrength(4, false, false).getAsDouble(), 1e-9);
		assertEquals(0.25, EchoBlooms.soundStrength(8, false, false).getAsDouble(), 1e-9);
		assertEquals(OptionalDouble.empty(), EchoBlooms.soundStrength(8.01, false, false));
		assertEquals(0.6, EchoBlooms.soundStrength(0, true, false).getAsDouble(), 1e-9);
		assertEquals(OptionalDouble.empty(), EchoBlooms.soundStrength(1, true, true), "a crouching source's step is silent");
		assertTrue(EchoBlooms.soundStrength(1, false, true).isPresent(), "other sounds from a crouching entity still count");
		assertTrue(EchoingSounds.isFootstep("block.stone.step"));
		assertTrue(EchoingSounds.isFootstep("entity.zombie.step"));
		assertFalse(EchoingSounds.isFootstep("block.wooden_door.open"));
	}

	@Test
	void passiveEchoesComeInFourSharedGroupsAndAreFaint() {
		Set<Integer> groups = new HashSet<>();
		for (int id = 0; id < 200; id++) {
			int g = EchoBlooms.passiveGroup(id);
			assertTrue(g >= 0 && g < EchoBlooms.PASSIVE_GROUPS);
			groups.add(g);
			assertEquals(g * 20, EchoBlooms.passivePhase(g));
		}
		assertEquals(4, groups.size(), "all four groups are used");
		for (int g = 0; g < 4; g++) {
			for (double t = 1000; t < 1160; t += 0.5) {
				List<EchoBlooms.Bloom> passive = EchoBlooms.passive(g, t);
				for (EchoBlooms.Bloom b : passive) {
					assertEquals(g * 20, Math.floorMod((long) b.tick(), EchoBlooms.PASSIVE_EVERY));
					assertEquals(EchoBlooms.PASSIVE, b.strength());
					assertTrue(b.aliveAt(t));
				}
			}
			// One echo per period: alive for its 74.25-tick life, then a gap before the next.
			assertEquals(1, EchoBlooms.passive(g, 8000 + g * 20 + 10).size());
			assertEquals(0, EchoBlooms.passive(g, 8000 + g * 20 + 78).size());
		}
		// Wearers of one group share the echo (same ticks, so the same hashed origins); other groups are 20 ticks apart.
		int a = 0;
		int b = 1;
		while (EchoBlooms.passiveGroup(b) != EchoBlooms.passiveGroup(a)) {
			b++;
		}
		EchoBlooms state = new EchoBlooms();
		assertEquals(state.blooms(a, 5000), state.blooms(b, 5000));
		// Never the white-hot core (0.75).
		double max = 0;
		for (double age = 0; age <= EchoBlooms.life(EchoBlooms.PASSIVE); age += 0.5) {
			for (double d = 0; d < 40; d += 0.25) {
				max = Math.max(max, EchoBlooms.contribution(d, age, EchoBlooms.PASSIVE));
			}
		}
		assertTrue(max < 0.75, "passive peak " + max);
	}

	@Test
	void onlyRealTriggersNeedAPerWearerTexture() {
		EchoBlooms blooms = new EchoBlooms();
		int id = 42;
		int group = EchoBlooms.passiveGroup(id);
		double t = 8000 + EchoBlooms.passivePhase(group) + 5; // inside the group's passive echo
		assertFalse(EchoBlooms.passive(group, t).isEmpty(), "passive echo alive");
		assertFalse(blooms.triggered(id, t), "passive only: the shared group frames, no own texture");
		assertTrue(blooms.sound(id, t, 1, false));
		assertTrue(blooms.triggered(id, t + 1), "a sound puts the wearer on its own texture");
		// Its own field includes the group's passive echo.
		assertTrue(blooms.blooms(id, t + 1).containsAll(EchoBlooms.passive(group, t + 1)));
		assertFalse(blooms.triggered(id, t + EchoBlooms.life(1) + 1), "back to the shared frames once it expires");
	}

	@Test
	void ownStepsRiseFromTheFeetAsAnArch() {
		List<EchoBlooms.Bloom> step = List.of(new EchoBlooms.Bloom(0, 0.6, true));
		// Early on, a sole texel is lit and a head texel is not.
		double feet = EchoBlooms.field(step, 9, 30, 64, 32, 2);
		double head = EchoBlooms.field(step, 12, 12, 64, 32, 2);
		assertTrue(feet > 0.2 && head < 0.01, "feet " + feet + " head " + head);
	}

	@Test
	void hitPointsLandOnTheStruckFace() {
		double h = 1.8;
		double mid = h * (1 - 13 / 32.0); // bodyY 13: the workbench's mid-torso row 25
		// Yaw 0 faces +Z; the wearer's right is -X.
		assertArrayEquals(new double[] {24, 25}, EchoBlooms.hitPoint(0, mid, 3, 0, h), 1e-9, "front");
		assertArrayEquals(new double[] {36, 25}, EchoBlooms.hitPoint(0, mid, -3, 0, h), 1e-9, "back");
		assertArrayEquals(new double[] {30, 25}, EchoBlooms.hitPoint(3, mid, 0, 0, h), 1e-9, "left");
		assertArrayEquals(new double[] {18, 25}, EchoBlooms.hitPoint(-3, mid, 0, 0, h), 1e-9, "right");
		assertArrayEquals(new double[] {12, 4}, EchoBlooms.hitPoint(0, 2.5, 3, 0, h), 1e-9, "above the head");
		// Body yaw turns the faces: yaw 90 faces -X, so a source at -X is in front.
		assertArrayEquals(new double[] {24, 25}, EchoBlooms.hitPoint(-3, mid, 0, 90, h), 1e-9, "front, turned");
		// A low hit lands on the legs, a high one on the head.
		double[] low = EchoBlooms.hitPoint(0, 0.2, 3, 0, h);
		assertEquals(6, low[0], 1e-9);
		assertTrue(low[1] >= 20 && low[1] <= 32, "legs row " + low[1]);
		double[] high = EchoBlooms.hitPoint(0, 1.7, 3, 0, h);
		assertEquals(12, high[0], 1e-9);
		assertTrue(high[1] >= 8 && high[1] < 16, "head row " + high[1]);
	}

	@Test
	void projectilesStrikeTheExactPoint() {
		double h = 1.8;
		double px = 1 / (32 / h); // blocks per model pixel
		double mid = h * (1 - 13 / 32.0);
		// Yaw 0: forward +Z, the wearer's right -X. 2 px right of center on the chest: front shows the right on its left.
		assertArrayEquals(new double[] {22, 25}, EchoBlooms.projectileHitPoint(-2 * px, mid, 3 * px, 0, h), 1e-9, "front, off-centre");
		assertArrayEquals(new double[] {26, 25}, EchoBlooms.projectileHitPoint(2 * px, mid, 3 * px, 0, h), 1e-9, "front, left of centre");
		// On the right side, 1 px toward the front.
		assertArrayEquals(new double[] {19, 25}, EchoBlooms.projectileHitPoint(-6 * px, mid, 1 * px, 0, h), 1e-9, "right side");
		// On the back, 1 px to the wearer's right.
		assertArrayEquals(new double[] {37, 25}, EchoBlooms.projectileHitPoint(-1 * px, mid, -3 * px, 0, h), 1e-9, "back");
		// Below the body: clamped to the soles, on the legs (boots).
		double[] low = EchoBlooms.projectileHitPoint(0, -0.5, 3 * px, 0, h);
		assertEquals(32, low[1], 1e-9);
		assertTrue(low[0] >= 4 && low[0] <= 8, "leg front " + low[0]);
		// Above the head: the head top, offset too.
		double[] top = EchoBlooms.projectileHitPoint(-2 * px, 2.0, 0, 0, h);
		assertArrayEquals(new double[] {10, 4}, top, 1e-9);
	}

	@Test
	void meleeUsesTheAttackersAim() {
		double h = 1.8;
		double half = 0.3;
		// Attacker in front (yaw 0 faces +Z) aims at the wearer's right shoulder.
		double[] eye = {0, 1.6, 2};
		double[] target = {-0.25, 1.3, half};
		double[] view = {target[0] - eye[0], target[1] - eye[1], target[2] - eye[2]};
		double[] hit = EchoBlooms.rayHit(eye, view, half, h);
		assertArrayEquals(target, hit, 1e-9);
		double[] p = EchoBlooms.meleeHitPoint(eye, view, half, h, 0);
		assertEquals(20, p[0], 1e-9, "the chest's right edge (texture left)");
		assertTrue(p[1] >= 20 && p[1] < 22, "shoulder row " + p[1]);
		// A swing that misses the box falls back to the face toward the attacker at its eye height.
		double[] away = {0, 0, 1};
		assertNull(EchoBlooms.rayHit(eye, away, half, h));
		assertArrayEquals(EchoBlooms.hitPoint(0, 1.6, 2, 0, h), EchoBlooms.meleeHitPoint(eye, away, half, h, 0), 1e-9);
	}

	@Test
	void hitBloomBypassesTheRestAndStartsAtTheStruckPoint() {
		EchoBlooms blooms = new EchoBlooms();
		assertTrue(blooms.sound(3, 50, 1, false));
		blooms.hit(3, 52, 24, 25);
		EchoBlooms.Bloom hit = blooms.stored(3).getLast();
		assertEquals(EchoBlooms.HIT, hit.strength());
		assertEquals(52, hit.tick());
		assertFalse(blooms.sound(3, 55, 1, false), "a hit starts a rest too");
		// Brightest near the struck point right after the hit.
		double near = EchoBlooms.field(List.of(hit), 24, 25, 64, 32, 53);
		double far = EchoBlooms.field(List.of(hit), 60, 2, 64, 32, 53);
		assertTrue(near > 0.5 && far < 0.01, "near " + near + " far " + far);
	}

	@Test
	void pruneDropsExpiredAndDepartedWearers() {
		EchoBlooms blooms = new EchoBlooms();
		blooms.sound(1, 0, 1, false);
		blooms.sound(2, 0, 1, false);
		blooms.prune(5, id -> id != 2);
		assertEquals(1, blooms.size());
		blooms.prune(200, id -> true);
		assertEquals(0, blooms.size());
	}

	@Test
	void hashMatchesTheWorkbench() {
		// Reference values from the workbench JS h01 (run in Node).
		assertEquals(0.49125140148476965, EchoBlooms.h01(1000, 7, 31), 1e-15);
		assertEquals(0.3824281784199244, EchoBlooms.h01(-5, 9, 37), 1e-15);
		assertEquals(0.43835600685289966, EchoBlooms.h01(123456789, 0, 53), 1e-15);
		for (int i = -100; i < 100; i++) {
			double v = EchoBlooms.h01(i, i * 3, 61);
			assertTrue(v >= 0 && v <= 1);
		}
	}

	@Test
	void heardSoundsStartOnTheFaceTowardThem() {
		EchoBlooms blooms = new EchoBlooms();
		double[] p = EchoBlooms.hitPoint(0, 0.9, -3, 0, 1.8); // behind
		assertTrue(blooms.heard(1, 100, 0.8, false, p[0], p[1]));
		assertFalse(blooms.heard(1, 105, 0.8, false, p[0], p[1]), "rest applies");
		EchoBlooms.Bloom b = blooms.stored(1).get(0);
		assertEquals(36, b.ox(), 1e-9);
		assertEquals(EchoBlooms.Trigger.SOUNDS, b.trigger());
		assertEquals(EchoBlooms.Face.FRONT, EchoBlooms.hitFace(0, 1, 3, 0, 1.8));
		assertEquals(EchoBlooms.Face.BACK, EchoBlooms.hitFace(0, 1, -3, 0, 1.8));
		assertEquals(EchoBlooms.Face.LEFT, EchoBlooms.hitFace(3, 1, 0, 0, 1.8));
		assertEquals(EchoBlooms.Face.RIGHT, EchoBlooms.hitFace(-3, 1, 0, 0, 1.8));
		assertEquals(EchoBlooms.Face.TOP, EchoBlooms.hitFace(0, 2.5, 3, 0, 1.8));
	}
}
