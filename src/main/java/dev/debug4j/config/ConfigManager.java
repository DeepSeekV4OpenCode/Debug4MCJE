package dev.debug4j.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import dev.debug4j.Debug4J;
import dev.debug4j.log.LogBuffer;
import dev.debug4j.log.LogTailer;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;

/**
 * Loads, saves and live-reloads {@code config/debug4mcje.json}. External edits
 * are picked up within a second; changes made in the UI are debounced and
 * written atomically.
 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder()
			.setPrettyPrinting()
			.disableHtmlEscaping()
			.create();

	private final Path file;
	private final Profiles profiles;
	private Config config = new Config();
	private long lastWrite;
	private long lastMtime;
	private long dirtySince;
	private boolean dirty;
	private int ticks;
	private boolean lastFullLog;
	private int lastBufferSize;

	public ConfigManager() {
		this.file = FabricLoader.getInstance().getConfigDir().resolve("debug4mcje.json");
		this.profiles = new Profiles(FabricLoader.getInstance().getConfigDir().resolve("debug4mcje").resolve("profiles"));
	}

	public Config get() {
		return config;
	}

	public Path file() {
		return file;
	}

	public Profiles profiles() {
		return profiles;
	}

	public void load() {
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				Config loaded = GSON.fromJson(reader, Config.class);
				if (loaded != null) config = loaded;
			} catch (IOException | JsonParseException e) {
				Debug4J.LOGGER.error("Could not read {}, using defaults", file, e);
			}
		}
		config.sanitize();
		saveNow();
		profiles.ensureDefaults(config);
		applyRuntime();
	}

	/** Replaces the active config, e.g. after loading a profile. */
	public void set(Config replacement) {
		config = replacement;
		config.sanitize();
		applyRuntime();
		saveNow();
	}

	public void markDirty() {
		dirty = true;
		dirtySince = System.currentTimeMillis();
	}

	public void saveNow() {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
				GSON.toJson(config, writer);
			}
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException atomicFailed) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
			lastWrite = System.currentTimeMillis();
			lastMtime = mtime();
			dirty = false;
		} catch (IOException e) {
			Debug4J.LOGGER.error("Could not save {}", file, e);
		}
	}

	public void tick() {
		if (++ticks % 20 != 0) return;
		// Apply console changes made through the options screen without waiting
		// for a full config reload.
		if (config.console.fullLog != lastFullLog || config.console.bufferSize != lastBufferSize) {
			applyRuntime();
		}
		long now = System.currentTimeMillis();
		long modified = mtime();
		if (modified > lastMtime && now - lastWrite > 750) {
			reload();
		} else if (dirty && now - dirtySince > 400) {
			saveNow();
		}
	}

	public void reload() {
		if (!Files.exists(file)) return;
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			Config loaded = GSON.fromJson(reader, Config.class);
			if (loaded != null) {
				config = loaded;
				config.sanitize();
				applyRuntime();
				Debug4J.LOGGER.info("Debug4J config reloaded");
			}
		} catch (IOException | JsonParseException e) {
			Debug4J.LOGGER.error("Could not reload {}", file, e);
		}
		lastMtime = mtime();
	}

	public void resetTab(Tab tab) {
		for (ConfigSchema.Def def : ConfigSchema.build(tab, config)) {
			try {
				def.field().set(def.owner(), def.defaultValue());
			} catch (IllegalAccessException e) {
				Debug4J.LOGGER.warn("Could not reset {}", def.field(), e);
			}
		}
		config.sanitize();
		applyRuntime();
		markDirty();
	}

	public List<String> listProfiles() {
		return profiles.list();
	}

	public boolean saveProfile(String name) {
		boolean ok = profiles.save(name, config);
		if (ok) {
			config.activeProfile = name;
			saveNow();
		}
		return ok;
	}

	public boolean loadProfile(String name) {
		Config loaded = profiles.load(name);
		if (loaded == null) return false;
		loaded.activeProfile = name;
		set(loaded);
		return true;
	}

	public boolean deleteProfile(String name) {
		return profiles.delete(name);
	}

	/** Applies a change immediately instead of waiting for the next tick. */
	public void apply() {
		applyRuntime();
		markDirty();
	}

	private void applyRuntime() {
		boolean fullChanged = config.console.fullLog != lastFullLog;
		lastFullLog = config.console.fullLog;
		lastBufferSize = config.console.bufferSize;

		if (Debug4J.LOGS != null) {
			int capacity = config.console.fullLog
					? LogBuffer.FULL_CAPACITY
					: config.console.bufferSize;
			Debug4J.LOGS.setCapacity(capacity);
		}
		if (fullChanged) {
			// Re-read latest.log so old lines appear immediately when the mode
			// is switched on, and are trimmed again when it is switched off.
			LogTailer.reload();
		}
		if (Debug4J.HUD != null) {
			Debug4J.HUD.invalidate();
		}
		Debug4J.applyKeys();
	}

	private long mtime() {
		try {
			return Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : 0;
		} catch (IOException e) {
			return 0;
		}
	}
}
