package io.github.mackle449.trimsgalore.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.trim.Oklab;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * The generator and the staleness check for the vanilla pigment files
 * ({@code common/src/main/resources/data/<ns>/trimsgalore/pigment/<material>.json}).
 *
 * <p>Regenerate after a Minecraft update (or a change to {@link Oklab}) with
 * {@code TRIMSGALORE_REGEN_PIGMENTS=1 ./gradlew test --tests '*PigmentGeneratorTest'} and commit the files. The numbers
 * are the vanilla trim palettes' 8 shades (read from the MC client jar on the test classpath) as OKLab, rounded to
 * 5 decimals: derived values, not copies of the PNGs.
 */
class PigmentGeneratorTest {
	/** The vanilla trim materials that are pigments (names = palettes). Not netherite: coal is the only dark neutral (user, 2026-11-20). */
	static final List<String> MATERIALS =
		List.of("quartz", "iron", "redstone", "copper", "gold", "emerald", "diamond", "lapis", "amethyst", "resin");

	/** Every material with a committed pigment file: the vanilla ones and our coal (palette in this mod's assets). */
	static final List<Identifier> ALL;

	static {
		List<Identifier> all = new ArrayList<>(MATERIALS.stream().map(Identifier::withDefaultNamespace).toList());
		all.add(Identifier.fromNamespaceAndPath("trimsgalore", "coal"));
		ALL = List.copyOf(all);
	}

	static String resourceDir(Identifier material) {
		return "/data/" + material.getNamespace() + "/trimsgalore/pigment/";
	}

	/** The 8 opaque shades of a vanilla material palette, as the game's jar has them. */
	static int[] vanillaPalette(String material) throws IOException {
		return palette(Identifier.withDefaultNamespace(material));
	}

	/** The 8 opaque shades of a trim material palette ({@code assets/<ns>/textures/palettes/trim/<path>.png}). */
	static int[] palette(Identifier material) throws IOException {
		String path = "/assets/" + material.getNamespace() + "/textures/palettes/trim/" + material.getPath() + ".png";
		try (InputStream in = PigmentGeneratorTest.class.getResourceAsStream(path)) {
			assertNotNull(in, path + " is not on the test classpath");
			BufferedImage image = ImageIO.read(in);
			int[] colors = new int[Pigment.SHADES];
			for (int i = 0; i < colors.length; i++) {
				colors[i] = image.getRGB(i, 0) | 0xFF000000;
			}
			return colors;
		}
	}

	static Pigment generate(Identifier material) throws IOException {
		List<Pigment.Lab> shades = new ArrayList<>();
		for (int argb : palette(material)) {
			double[] lab = Oklab.fromArgb(argb);
			shades.add(new Pigment.Lab(round(lab[0]), round(lab[1]), round(lab[2])));
		}
		return new Pigment(material, shades);
	}

	private static double round(double v) {
		return Math.round(v * 1e5) / 1e5;
	}

	private static String format(Pigment pigment) {
		StringBuilder out = new StringBuilder("{\n\t\"material\": \"" + pigment.material() + "\",\n\t\"shades\": [\n");
		for (int i = 0; i < pigment.shades().size(); i++) {
			Pigment.Lab lab = pigment.shades().get(i);
			out.append("\t\t[").append(lab.l()).append(", ").append(lab.a()).append(", ").append(lab.b()).append(']')
				.append(i < pigment.shades().size() - 1 ? ",\n" : "\n");
		}
		return out.append("\t]\n}\n").toString();
	}

	@Test
	void committedPigmentFilesMatchTheJar() throws IOException {
		boolean regenerate = System.getenv("TRIMSGALORE_REGEN_PIGMENTS") != null;
		for (Identifier material : ALL) {
			Pigment expected = generate(material);
			if (regenerate) {
				Path dir = Path.of("../common/src/main/resources" + resourceDir(material));
				Files.createDirectories(dir);
				Files.writeString(dir.resolve(material.getPath() + ".json"), format(expected), StandardCharsets.UTF_8);
				continue; // the classpath copy is only refreshed by the next build
			}
			String path = resourceDir(material) + material.getPath() + ".json";
			try (InputStream in = PigmentGeneratorTest.class.getResourceAsStream(path)) {
				assertNotNull(in, path + " is missing: run the generator (see this class's comment)");
				try (Reader reader = new java.io.InputStreamReader(in, StandardCharsets.UTF_8)) {
					JsonElement json = JsonParser.parseReader(reader);
					Pigment committed = Pigment.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
					assertEquals(expected, committed, material + ".json is stale: run the generator (see this class's comment)");
				}
			}
		}
	}
}
