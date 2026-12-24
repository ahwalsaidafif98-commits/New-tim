package io.github.mackle449.trimsgalore.client.mortar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MortarSpinTest {
	private static double run(MortarSpin spin, double from, double seconds) {
		double a = 0;
		for (double t = from; t <= from + seconds; t += 1.0 / 60) {
			a = spin.angleAt(t);
		}
		return a;
	}

	@Test
	void eachStepTurnsOnceMoreAndRestsOffTheStart() {
		MortarSpin spin = new MortarSpin();
		spin.observe(0, 4, 2);
		spin.angleAt(0);
		spin.observe(1, 4, 2);
		double a = run(spin, 0, 5);
		assertEquals(MortarSpin.STEP, a, 0.01);
		assertTrue(Math.abs(a % Math.TAU) > 1.0);
		spin.observe(2, 4, 2);
		spin.observe(3, 4, 2);
		assertEquals(3 * MortarSpin.STEP, spin.target(), 1e-9);
	}

	@Test
	void finalStepKeepsSpinningOut() {
		MortarSpin spin = new MortarSpin();
		spin.observe(3, 4, 2);
		spin.angleAt(0);
		spin.observe(0, 4, 0); // the bowl emptied on the last step
		assertEquals(MortarSpin.STEP, spin.target(), 1e-9);
		assertEquals(MortarSpin.STEP, run(spin, 0, 5), 0.01);
	}

	@Test
	void firstSightDoesNotSpinAndSpeedIsCapped() {
		MortarSpin spin = new MortarSpin();
		spin.observe(5, 8, 4);
		assertEquals(0.0, spin.target());
		for (int i = 0; i < 20; i++) {
			spin.observe(6 + i, 40, 4);
		}
		double prev = spin.angleAt(0);
		for (double t = 1.0 / 60; t < 1.0; t += 1.0 / 60) {
			double a = spin.angleAt(t);
			assertTrue((a - prev) * 60 <= MortarSpin.MAX_SPEED + 0.5);
			prev = a;
		}
	}

	@Test
	void multiStepJumpSnapsWithoutTurnButSingleStepSpins() {
		MortarSpin spin = new MortarSpin();
		spin.observe(1, 8, 4);
		spin.observe(5, 8, 4); // seen again after being out of range
		assertEquals(0.0, spin.target());
		spin.observe(6, 8, 4);
		assertEquals(MortarSpin.STEP, spin.target(), 1e-9);
	}
}
