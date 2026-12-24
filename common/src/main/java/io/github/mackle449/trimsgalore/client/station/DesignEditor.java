package io.github.mackle449.trimsgalore.client.station;

import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import io.github.mackle449.trimsgalore.trim.PieceRegions.Region;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * The editor's state, free of any screen or client class so it can be unit-tested: the design being drawn (both
 * {@link Cells} layers and the name), the piece being edited, the tool (plain or pinned shade) and the undo history.
 *
 * <p>Coordinates are sheet coordinates of a layer (0-63, 0-31). A cell is editable only if it lies inside one of the
 * current piece's {@link PieceRegions} on that layer; every other edit is ignored. What the previewed armor's own
 * texture leaves open does not matter (user, 2026-11-27): a worn design draws those cells too.
 *
 * <p><b>Strokes.</b> A drag is one undo step: {@link #beginStroke()}, any number of {@link #paint}, {@link #endStroke()}.
 * The step is recorded on the first paint that changes something (a stroke that changes nothing leaves no step), and
 * any new change clears the redo history. A paint outside a stroke is a stroke of its own. History is bounded to
 * {@link #UNDO_LIMIT} steps; older ones are dropped.
 */
public final class DesignEditor {
	/** Undo steps kept (the spec asks for at least 32). */
	public static final int UNDO_LIMIT = 64;
	public static final EquipmentSlot[] PIECES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** The armors the station can show under the drawing, in cycle order (equipment asset names; turtle = its scute). */
	public static final List<String> ARMORS = io.github.mackle449.trimsgalore.client.ArmorSets.ALL;

	/** True if the armor cycle offers {@code armor} for {@code piece}: everything, but the turtle only for the helmet. */
	public static boolean armorOk(String armor, EquipmentSlot piece) {
		return !"turtle".equals(armor) || piece == EquipmentSlot.HEAD;
	}

	/** Both layers at one moment (what an undo step restores). */
	public record Snapshot(Cells layer1, Cells layer2) {
	}

	private Cells layer1 = Cells.empty();
	private Cells layer2 = Cells.empty();
	private Optional<String> name = Optional.empty();
	private EquipmentSlot piece = EquipmentSlot.HEAD;
	private boolean advanced;
	private int shade;
	private final Deque<Snapshot> undo = new ArrayDeque<>();
	private final Deque<Snapshot> redo = new ArrayDeque<>();
	private boolean inStroke;
	private boolean strokeRecorded;
	private Snapshot strokeStart;
	private int version;

	// ---- tool and piece ---------------------------------------------------------------------------------

	public EquipmentSlot piece() {
		return piece;
	}

	/** Switches the edited piece (a no-op for a non-armor slot). Does not touch the history. */
	public void setPiece(EquipmentSlot piece) {
		if (PieceRegions.isArmorSlot(piece)) {
			this.piece = piece;
		}
	}

	public boolean advanced() {
		return advanced;
	}

	public void setAdvanced(boolean advanced) {
		this.advanced = advanced;
	}

	public int shade() {
		return shade;
	}

	/** The pinned shade painted in advanced mode, 0-7 (out of range values are clamped). */
	public void setShade(int shade) {
		this.shade = Math.clamp(shade, 0, 7);
	}

	/** The cell value a draw stroke writes with the current tool. */
	public int drawValue() {
		return advanced ? Cells.pinned(shade) : Cells.DRAWN;
	}

	// ---- design -----------------------------------------------------------------------------------------

	public Cells layer(int layer) {
		return layer == 1 ? layer1 : layer2;
	}

	public int cell(int layer, int x, int y) {
		return layer(layer).get(x, y);
	}

	public Optional<String> name() {
		return name;
	}

	/** Blank or whitespace-only text means no name; longer text is cut to {@link TrimDesign#MAX_NAME_LENGTH}. */
	public void setName(String text) {
		name = TrimDesign.cleanName(text);
	}

	/** The design as drawn (not necessarily valid: an empty drawing fails {@link TrimDesign#validate()}). */
	public TrimDesign design() {
		return new TrimDesign(name, layer1, layer2);
	}

	/**
	 * Replaces the cells and name with {@code design}; the piece and tool stay. A non-empty previous drawing stays
	 * reachable as one undo step (a load that changes nothing records none); redo is dropped.
	 */
	public void load(TrimDesign design) {
		inStroke = false;
		if (!layer1.equals(design.layer1()) || !layer2.equals(design.layer2())) {
			if (!layer1.isEmpty() || !layer2.isEmpty()) {
				record(snapshot());
			}
		}
		redo.clear();
		layer1 = design.layer1();
		layer2 = design.layer2();
		name = design.name();
		version++;
	}

	/**
	 * Loads {@code design} onto {@code pieces} only: their regions take its cells (empty where it has none), the other
	 * pieces keep theirs. The name is the loaded one only if every piece is loaded. One undo step, like
	 * {@link #load(TrimDesign)}; no pieces, no change.
	 */
	public void load(TrimDesign design, Set<EquipmentSlot> pieces) {
		if (pieces.containsAll(Arrays.asList(PIECES))) {
			load(design);
			return;
		}
		if (pieces.isEmpty()) {
			return;
		}
		Cells c1 = layer1;
		Cells c2 = layer2;
		for (EquipmentSlot slot : pieces) {
			for (Region r : PieceRegions.regions(slot)) {
				for (int y = r.y(); y < r.y() + r.h(); y++) {
					for (int x = r.x(); x < r.x() + r.w(); x++) {
						if (r.layer() == 1) {
							c1 = copy(design.layer1(), c1, x, y);
						} else {
							c2 = copy(design.layer2(), c2, x, y);
						}
					}
				}
			}
		}
		load(new TrimDesign(name, c1, c2));
	}

	private static Cells copy(Cells from, Cells to, int x, int y) {
		int value = from.get(x, y);
		return to.get(x, y) == value ? to : to.with(x, y, value);
	}

	/** The drawing, name and undo/redo history (snapshots are immutable, so sharing them is safe); not tool or piece. */
	public record Memory(Cells layer1, Cells layer2, Optional<String> name, List<Snapshot> undo, List<Snapshot> redo) {
	}

	public Memory memory() {
		return new Memory(layer1, layer2, name, List.copyOf(undo), List.copyOf(redo));
	}

	/** Restores a {@link #memory()}; the piece and tool stay. */
	public void restore(Memory m) {
		layer1 = m.layer1();
		layer2 = m.layer2();
		name = m.name();
		undo.clear();
		redo.clear();
		m.undo().forEach(s -> undo.addLast(s));
		m.redo().forEach(s -> redo.addLast(s));
		inStroke = false;
		version++;
	}

	/** Bumps on every change to the design or its name source, so a view can cache what it derives from it. */
	public int version() {
		return version;
	}

	/** True if {@code (x, y)} on {@code layer} is inside one of the current piece's regions. */
	public boolean editable(int layer, int x, int y) {
		return regionAt(layer, x, y) != null;
	}

	private Region regionAt(int layer, int x, int y) {
		for (Region r : PieceRegions.regions(piece)) {
			if (r.layer() == layer && x >= r.x() && x < r.x() + r.w() && y >= r.y() && y < r.y() + r.h()) {
				return r;
			}
		}
		return null;
	}

	// ---- painting ---------------------------------------------------------------------------------------

	public void beginStroke() {
		inStroke = true;
		strokeRecorded = false;
		strokeStart = snapshot();
	}

	public void endStroke() {
		inStroke = false;
		strokeStart = null;
	}

	/**
	 * Draws (with the current tool) or erases one cell; returns true if the design changed. Cells outside the current
	 * piece's regions, and cells that already hold the value, are left alone.
	 */
	public boolean paint(int layer, int x, int y, boolean erase) {
		if (!editable(layer, x, y)) {
			return false;
		}
		int value = erase ? Cells.EMPTY : drawValue();
		if (cell(layer, x, y) == value) {
			return false;
		}
		Snapshot before = inStroke ? strokeStart : snapshot();
		record(before);
		set(layer, layer(layer).with(x, y, value));
		return true;
	}

	/** Erases every cell of the current piece (one undo step); returns true if anything was cleared. */
	public boolean clearPiece() {
		Cells c1 = layer1;
		Cells c2 = layer2;
		for (Region r : PieceRegions.regions(piece)) {
			for (int y = r.y(); y < r.y() + r.h(); y++) {
				for (int x = r.x(); x < r.x() + r.w(); x++) {
					if (r.layer() == 1) {
						c1 = c1.get(x, y) == Cells.EMPTY ? c1 : c1.with(x, y, Cells.EMPTY);
					} else {
						c2 = c2.get(x, y) == Cells.EMPTY ? c2 : c2.with(x, y, Cells.EMPTY);
					}
				}
			}
		}
		if (c1.equals(layer1) && c2.equals(layer2)) {
			return false;
		}
		record(snapshot());
		layer1 = c1;
		layer2 = c2;
		version++;
		return true;
	}

	// ---- history ----------------------------------------------------------------------------------------

	public boolean canUndo() {
		return !undo.isEmpty();
	}

	public boolean canRedo() {
		return !redo.isEmpty();
	}

	public int undoDepth() {
		return undo.size();
	}

	public boolean undo() {
		if (undo.isEmpty()) {
			return false;
		}
		redo.push(snapshot());
		restore(undo.pop());
		return true;
	}

	public boolean redo() {
		if (redo.isEmpty()) {
			return false;
		}
		undo.push(snapshot());
		restore(redo.pop());
		return true;
	}

	private Snapshot snapshot() {
		return new Snapshot(layer1, layer2);
	}

	private void restore(Snapshot s) {
		layer1 = s.layer1();
		layer2 = s.layer2();
		inStroke = false;
		version++;
	}

	private void set(int layer, Cells cells) {
		if (layer == 1) {
			layer1 = cells;
		} else {
			layer2 = cells;
		}
		version++;
	}

	/** Pushes {@code before} as an undo step unless this stroke already did; any new change drops the redo steps. */
	private void record(Snapshot before) {
		if (inStroke) {
			if (strokeRecorded) {
				return;
			}
			strokeRecorded = true;
		}
		redo.clear();
		undo.push(before);
		while (undo.size() > UNDO_LIMIT) {
			undo.removeLast();
		}
	}

	/** The regions of the current piece (the screen draws these as the net). */
	public List<Region> regions() {
		return PieceRegions.regions(piece);
	}
}
