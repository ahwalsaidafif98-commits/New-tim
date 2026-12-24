package io.github.mackle449.trimsgalore.pricing;

import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import java.io.Reader;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Every loaded {@link Pigment} by material id, in id order (so pricing is deterministic). A file's {@code material}
 * must equal its path ({@code data/<ns>/trimsgalore/pigment/<path>.json}); a pack's file replaces a lower pack's.
 */
public record PigmentTable(Map<Identifier, Pigment> pigments) {
	public static final PigmentTable EMPTY = new PigmentTable(Map.of());

	private static final FileToIdConverter FILES = FileToIdConverter.json("trimsgalore/pigment");
	private static volatile PigmentTable current = EMPTY;

	public PigmentTable {
		pigments = Collections.unmodifiableMap(new TreeMap<>(pigments));
	}

	public static PigmentTable of(Collection<Pigment> pigments) {
		Map<Identifier, Pigment> map = new TreeMap<>();
		for (Pigment p : pigments) {
			map.put(p.material(), p);
		}
		return new PigmentTable(map);
	}

	private static volatile PigmentTable synced = EMPTY;

	/** Client: the table the server sent ({@link PricingDataPayload}); empty before it arrives. */
	public static PigmentTable synced() {
		return synced;
	}

	/** Client: stores the server's table. */
	public static void setSynced(PigmentTable table) {
		synced = table;
	}

	/** The table of the running server (empty before the first load). */
	public static PigmentTable current() {
		return current;
	}

	public boolean isEmpty() {
		return pigments.isEmpty();
	}

	/** Registers the datapack reload listener that fills {@link #current()}. */
	public static void register() {
		Services.DATA.registerServerReloadListener(TrimsGalore.id("pigments"), new Loader());
	}

	private static final class Loader extends SimplePreparableReloadListener<PigmentTable> {
		@Override
		protected PigmentTable prepare(ResourceManager manager, ProfilerFiller profiler) {
			Map<Identifier, Pigment> out = new TreeMap<>();
			for (Map.Entry<Identifier, Resource> e : FILES.listMatchingResources(manager).entrySet()) {
				Identifier id = FILES.fileToId(e.getKey());
				try (Reader reader = e.getValue().openAsReader()) {
					Pigment pigment = Pigment.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).getOrThrow();
					if (!pigment.material().equals(id)) {
						throw new IllegalArgumentException("material " + pigment.material() + " does not match the file name " + id);
					}
					out.put(id, pigment);
				} catch (Exception ex) {
					TrimsGalore.LOGGER.error("Bad pigment {} in pack {}: {}", e.getKey(), e.getValue().sourcePackId(), ex.toString());
				}
			}
			return new PigmentTable(out);
		}

		@Override
		protected void apply(PigmentTable table, ResourceManager manager, ProfilerFiller profiler) {
			current = table;
		}
	}
}
