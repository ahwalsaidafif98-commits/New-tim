package io.github.mackle449.trimsgalore.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Rules for {@code common/}: no loader references, server code never touches client classes, and the access
 * transformer equals the access widener. Plain substring checks on file content (comments count). The working
 * directory is {@code fabric/}.
 */
class CommonModuleRulesTest {
	private static final Path COMMON = Path.of("../common/src/main");
	private static final String CLIENT_DIR = "io/github/mackle449/trimsgalore/client/";

	/** Relative ('/'-separated) path of each common java file, with its content. */
	private static List<String[]> javaFiles() throws IOException {
		Path root = COMMON.resolve("java");
		List<String[]> files = new ArrayList<>();
		try (Stream<Path> walk = Files.walk(root)) {
			for (Path p : walk.filter(f -> f.toString().endsWith(".java")).toList()) {
				files.add(new String[] {root.relativize(p).toString().replace('\\', '/'), Files.readString(p)});
			}
		}
		assertTrue(files.size() > 100, "common's sources not found from " + Path.of("").toAbsolutePath());
		return files;
	}

	@Test
	void noLoaderReferences() throws IOException {
		List<String> bad = new ArrayList<>();
		for (String[] f : javaFiles()) {
			if (f[1].contains("net.fabricmc") || f[1].contains("net.neoforged")) {
				bad.add(f[0]);
			}
		}
		assertTrue(bad.isEmpty(), "loader references in common: " + bad);
	}

	/** Approximates the old split's compile-time guard (a dedicated server never loads client classes); reflection is not checked. */
	@Test
	void serverCodeIsClientFree() throws IOException {
		List<String> bad = new ArrayList<>();
		for (String[] f : javaFiles()) {
			String path = f[0];
			boolean clientSide = path.startsWith(CLIENT_DIR)
				|| path.matches("io/github/mackle449/trimsgalore/platform/Client[^/]*\\.java");
			if (!clientSide && (f[1].contains("net.minecraft.client.") || f[1].contains("io.github.mackle449.trimsgalore.client."))) {
				bad.add(path);
			}
		}
		assertTrue(bad.isEmpty(), "server code touching client classes: " + bad);
	}

	@Test
	void accessTransformerMatchesAccessWidener() throws IOException {
		Set<String> at = new TreeSet<>();
		for (String line : Files.readAllLines(COMMON.resolve("resources/META-INF/accesstransformer.cfg"))) {
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] t = line.trim().split("\\s+");
			at.add(t[1] + " " + t[2]);
		}
		Set<String> aw = new TreeSet<>();
		for (String line : Files.readAllLines(Path.of("src/main/resources/trimsgalore.accesswidener"))) {
			if (line.isBlank() || line.startsWith("#") || line.startsWith("accessWidener")) {
				continue;
			}
			String[] t = line.trim().split("\\s+");
			aw.add(t[2].replace('/', '.') + " " + t[3]);
		}
		assertEquals(aw, at, "access transformer and access widener differ");
	}
}
