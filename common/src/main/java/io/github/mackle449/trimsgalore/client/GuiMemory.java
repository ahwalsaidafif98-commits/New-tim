package io.github.mackle449.trimsgalore.client;

import io.github.mackle449.trimsgalore.client.station.DesignEditor;
import io.github.mackle449.trimsgalore.client.tuner.TunerPalette;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * What the Dust Tuner and Trimming Station were doing when last closed, so reopening brings it back. Per player,
 * client-side, session only: a static holder cleared on disconnect; nothing goes to the server or into saves.
 */
public final class GuiMemory {
	/**
	 * The tuner's restorable state (not the open page or the Load popup); {@code view3d} = the 3D view is open,
	 * {@code walk} = its stand walks.
	 */
	public record Tuner(TunerPalette.Memory palette, Optional<Identifier> style, boolean glow, int count,
		Map<Identifier, TreeMap<String, Value>> advanced, Set<Identifier> advancedOn, boolean view3d, boolean walk,
		Optional<Picks> picks) {
		public Tuner {
			advanced = deepCopy(advanced);
			advancedOn = Set.copyOf(advancedOn);
		}

		public Tuner(TunerPalette.Memory palette, Optional<Identifier> style, boolean glow, int count,
			Map<Identifier, TreeMap<String, Value>> advanced, Set<Identifier> advancedOn, boolean view3d, boolean walk) {
			this(palette, style, glow, count, advanced, advancedOn, view3d, walk, Optional.empty());
		}

		public Tuner(TunerPalette.Memory palette, Optional<Identifier> style, boolean glow, int count,
			Map<Identifier, TreeMap<String, Value>> advanced, Set<Identifier> advancedOn) {
			this(palette, style, glow, count, advanced, advancedOn, false, false);
		}
	}

	/** The tuner's preview choices: the armor set (index in {@code ArmorSets.FULL}) and the trim pattern's id. */
	public record Picks(int armor, Optional<Identifier> pattern) {
	}

	/**
	 * The station's preview choice: a vanilla material, or a dust ({@code dust} not empty, shown as {@code dustName},
	 * from picker tab {@code tab}) and the armor set name.
	 */
	public record Preview(Identifier material, ItemStack dust, String dustName, int tab, String armor) {
		public Preview {
			dust = dust.copy();
		}
	}

	/**
	 * The station's restorable state (not tools, shade or the preview piece); {@code view3d} = the 3D view is open,
	 * {@code walk} = its stand walks.
	 */
	public record Station(DesignEditor.Memory editor, String name, boolean view3d, boolean walk, Optional<Preview> preview) {
		public Station(DesignEditor.Memory editor, String name, boolean view3d, boolean walk) {
			this(editor, name, view3d, walk, Optional.empty());
		}

		public Station(DesignEditor.Memory editor, String name) {
			this(editor, name, false, false);
		}
	}

	private static Tuner tuner;
	private static Station station;
	private static DesignPage stationPage = DesignPage.VANILLA;
	private static DesignPage tunerPage = DesignPage.VANILLA;

	private GuiMemory() {
	}

	public static Optional<Tuner> tuner() {
		return Optional.ofNullable(tuner);
	}

	public static void rememberTuner(Tuner state) {
		tuner = state;
	}

	public static Optional<Station> station() {
		return Optional.ofNullable(station);
	}

	public static void rememberStation(Station state) {
		station = state;
	}

	/** The design-list page (vanilla / journal) the station popup or the tuner pattern picker last showed. */
	public static DesignPage designPage(boolean station) {
		return station ? stationPage : tunerPage;
	}

	public static void rememberDesignPage(boolean station, DesignPage page) {
		if (station) {
			stationPage = page;
		} else {
			tunerPage = page;
		}
	}

	/** Forgets everything (on disconnect). */
	public static void clear() {
		stationPage = DesignPage.VANILLA;
		tunerPage = DesignPage.VANILLA;
		tuner = null;
		station = null;
	}

	public static Map<Identifier, TreeMap<String, Value>> deepCopy(Map<Identifier, TreeMap<String, Value>> in) {
		Map<Identifier, TreeMap<String, Value>> out = new java.util.HashMap<>();
		in.forEach((k, v) -> out.put(k, new TreeMap<>(v)));
		return out;
	}
}
