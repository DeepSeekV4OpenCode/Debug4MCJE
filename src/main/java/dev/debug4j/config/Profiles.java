package dev.debug4j.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.debug4j.Debug4J;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Named configuration presets stored next to the main config. */
public final class Profiles {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private final Path directory;

	public Profiles(Path directory) {
		this.directory = directory;
	}

	public List<String> list() {
		List<String> names = new ArrayList<>();
		if (!Files.isDirectory(directory)) return names;
		try (Stream<Path> stream = Files.list(directory)) {
			stream.filter(p -> p.getFileName().toString().endsWith(".json"))
					.map(p -> p.getFileName().toString().replaceFirst("\\.json$", ""))
					.sorted(String.CASE_INSENSITIVE_ORDER)
					.forEach(names::add);
		} catch (IOException e) {
			Debug4J.LOGGER.warn("Could not list profiles", e);
		}
		return names;
	}

	public boolean save(String name, Config config) {
		String clean = clean(name);
		if (clean.isEmpty()) return false;
		try {
			Files.createDirectories(directory);
			try (Writer writer = Files.newBufferedWriter(directory.resolve(clean + ".json"), StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
			return true;
		} catch (IOException e) {
			Debug4J.LOGGER.error("Could not save profile {}", clean, e);
			return false;
		}
	}

	public Config load(String name) {
		Path file = directory.resolve(clean(name) + ".json");
		if (!Files.exists(file)) return null;
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			Config config = GSON.fromJson(reader, Config.class);
			if (config != null) {
				config.sanitize();
				return config;
			}
		} catch (IOException e) {
			Debug4J.LOGGER.error("Could not load profile {}", name, e);
		}
		return null;
	}

	public boolean delete(String name) {
		try {
			return Files.deleteIfExists(directory.resolve(clean(name) + ".json"));
		} catch (IOException e) {
			Debug4J.LOGGER.warn("Could not delete profile {}", name, e);
			return false;
		}
	}

	/** Creates the three built-in presets on first launch without overwriting user edits. */
	public void ensureDefaults(Config current) {
		if (!Files.isDirectory(directory)) {
			saveBuiltIn("Dev", current, config -> {
				config.general.debugHudEnabled = true;
				config.hud.enabled = true;
				config.hud.fadeSeconds = 0;
				config.console.bufferSize = 8000;
				config.overlays.chunkBorders = true;
				config.overlays.lightOverlay = true;
				config.overlays.entityPaths = true;
				config.overlays.collisionBoxes = true;
				config.network.packetLog = true;
				config.performance.frameHistory = 600;
			});
			saveBuiltIn("Performance", current, config -> {
				config.general.debugHudEnabled = true;
				config.hud.enabled = false;
				config.overlays.chunkBorders = false;
				config.overlays.lightOverlay = false;
				config.overlays.entityPaths = false;
				config.overlays.collisionBoxes = false;
				config.overlays.hitboxes = false;
				config.network.packetLog = false;
				config.performance.frameHistory = 120;
				config.performance.statsIntervalMs = 500;
			});
			saveBuiltIn("Minimal", current, config -> {
				config.general.debugHudEnabled = true;
				config.hud.enabled = false;
				config.overlays.chunkBorders = false;
				config.overlays.lightOverlay = false;
				config.overlays.entityPaths = false;
				config.overlays.collisionBoxes = false;
				config.overlays.hitboxes = false;
				config.network.packetLog = false;
			});
		}
	}

	private void saveBuiltIn(String name, Config base, java.util.function.Consumer<Config> tweak) {
		Path file = directory.resolve(name + ".json");
		if (Files.exists(file)) return;
		Config copy = GSON.fromJson(GSON.toJson(base), Config.class);
		if (copy == null) copy = new Config();
		copy.activeProfile = name;
		tweak.accept(copy);
		copy.sanitize();
		save(name, copy);
	}

	private static String clean(String name) {
		if (name == null) return "";
		return name.trim().replaceAll("[^A-Za-z0-9 _-]", "").replace(' ', '_').toLowerCase(Locale.ROOT);
	}
}
