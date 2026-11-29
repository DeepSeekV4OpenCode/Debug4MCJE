package dev.debug4j.config;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.log.LogLevel;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Serialized configuration. Gson writes every public field, including nested
 * objects and the widget layout map. Unknown fields are ignored, missing fields
 * keep their Java default, which makes forward/backward compatible configs easy.
 */
public final class Config {
	public General general = new General();
	public Console console = new Console();
	public Hud hud = new Hud();
	public Overlays overlays = new Overlays();
	public Network network = new Network();
	public Performance performance = new Performance();
	public Keys keys = new Keys();

	/** Per-widget layout, keyed by stable widget id. */
	public Map<String, WidgetCfg> widgets = new LinkedHashMap<>();

	public String activeProfile = "Default";

	public void sanitize() {
		if (general == null) general = new General();
		if (console == null) console = new Console();
		if (hud == null) hud = new Hud();
		if (overlays == null) overlays = new Overlays();
		if (network == null) network = new Network();
		if (performance == null) performance = new Performance();
		if (keys == null) keys = new Keys();
		if (widgets == null) widgets = new LinkedHashMap<>();
		if (activeProfile == null || activeProfile.isBlank()) activeProfile = "Default";

		console.bufferSize = clamp(console.bufferSize, 500, 100_000);
		console.maxLineLength = clamp(console.maxLineLength, 120, 4000);

		hud.xPercent = clamp(hud.xPercent, 0, 100);
		hud.yPercent = clamp(hud.yPercent, 0, 100);
		hud.width = clamp(hud.width, 180, 1200);
		hud.height = clamp(hud.height, 60, 600);
		hud.scale = clamp(hud.scale, 0.5f, 2.0f);
		hud.opacity = clamp(hud.opacity, 0, 255);
		hud.maxLines = clamp(hud.maxLines, 1, 60);
		hud.fadeSeconds = clamp(hud.fadeSeconds, 0, 120);
		hud.autoShowSeconds = clamp(hud.autoShowSeconds, 1, 60);

		overlays.chunkBorderRadius = clamp(overlays.chunkBorderRadius, 1, 16);
		overlays.lightRadius = clamp(overlays.lightRadius, 2, 32);
		overlays.lightThreshold = clamp(overlays.lightThreshold, 0, 15);
		overlays.lightRefreshTicks = clamp(overlays.lightRefreshTicks, 5, 400);
		overlays.entityPathLength = clamp(overlays.entityPathLength, 5, 400);
		overlays.entityPathRange = clamp(overlays.entityPathRange, 4, 128);
		overlays.collisionRadius = clamp(overlays.collisionRadius, 1, 16);
		overlays.structureRadius = clamp(overlays.structureRadius, 1, 8);
		overlays.structureRefreshTicks = clamp(overlays.structureRefreshTicks, 20, 1200);
		overlays.lineWidth = clamp(overlays.lineWidth, 0.5f, 4.0f);

		network.packetLogSize = clamp(network.packetLogSize, 50, 10_000);

		performance.frameHistory = clamp(performance.frameHistory, 60, 2400);
		performance.statsIntervalMs = clamp(performance.statsIntervalMs, 50, 2000);
		performance.graphHeight = clamp(performance.graphHeight, 8, 120);

		for (WidgetCfg cfg : widgets.values()) {
			if (cfg == null) continue;
			// x < 0 means "not positioned yet": the HUD stacks the widget in the
			// default vanilla-style column instead of pinning it to a corner.
			if (cfg.x >= 0) cfg.x = clamp(cfg.x, 0f, 0.98f);
			cfg.y = clamp(cfg.y, 0f, 0.98f);
			cfg.scale = clamp(cfg.scale, 0.4f, 2.5f);
		}
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}

	public static final class General {
		@Option(key = "general.enabled", tab = Tab.GENERAL)
		public boolean enabled = true;

		@Option(key = "general.debugHud", tab = Tab.GENERAL)
		public boolean debugHudEnabled = true;

		@Option(key = "general.welcome", tab = Tab.GENERAL)
		public boolean welcomeMessage = true;

		@Option(key = "general.safetyNotice", tab = Tab.GENERAL)
		public boolean safetyNotice = true;

		@Option(key = "general.reduceMotion", tab = Tab.GENERAL)
		public boolean reduceMotion = false;

		@Option(key = "general.chatFeedback", tab = Tab.GENERAL)
		public boolean chatFeedback = true;
	}

	public static final class Console {
		@Option(key = "console.bufferSize", tab = Tab.CONSOLE, min = 500, max = 100_000)
		public int bufferSize = 4000;

		/**
		 * Reads the complete {@code latest.log}, keeps a much larger buffer and
		 * ignores every console filter. This is the "show every line" mode.
		 */
		@Option(key = "console.fullLog", tab = Tab.CONSOLE)
		public boolean fullLog = false;

		@Option(key = "console.maxLineLength", tab = Tab.CONSOLE, min = 120, max = 4000)
		public int maxLineLength = 1000;

		@Option(key = "console.timestamps", tab = Tab.CONSOLE)
		public boolean showTimestamps = true;

		@Option(key = "console.level", tab = Tab.CONSOLE)
		public boolean showLevel = true;

		@Option(key = "console.thread", tab = Tab.CONSOLE)
		public boolean showThread = true;

		@Option(key = "console.logger", tab = Tab.CONSOLE)
		public boolean showLogger = false;

		@Option(key = "console.source", tab = Tab.CONSOLE)
		public boolean showSource = false;

		@Option(key = "console.trace", tab = Tab.CONSOLE)
		public boolean levelTrace = false;

		@Option(key = "console.debug", tab = Tab.CONSOLE)
		public boolean levelDebug = false;

		@Option(key = "console.info", tab = Tab.CONSOLE)
		public boolean levelInfo = true;

		@Option(key = "console.warn", tab = Tab.CONSOLE)
		public boolean levelWarn = true;

		@Option(key = "console.error", tab = Tab.CONSOLE)
		public boolean levelError = true;

		@Option(key = "console.fatal", tab = Tab.CONSOLE)
		public boolean levelFatal = true;

		@Option(key = "console.regex", tab = Tab.CONSOLE)
		public boolean regexSearch = false;

		@Option(key = "console.caseSensitive", tab = Tab.CONSOLE)
		public boolean caseSensitive = false;

		@Option(key = "console.autoScroll", tab = Tab.CONSOLE)
		public boolean autoScroll = true;

		@Option(key = "console.commandInput", tab = Tab.CONSOLE)
		public boolean commandInput = true;

		@Option(key = "console.chat", tab = Tab.CONSOLE)
		public boolean chatMessages = true;

		@Option(key = "console.integratedServer", tab = Tab.CONSOLE)
		public boolean integratedServer = true;

		@Option(key = "console.exportDir", tab = Tab.CONSOLE, text = true)
		public String exportDirectory = "logs/debug4j";
	}

	public static final class Hud {
		@Option(key = "hud.enabled", tab = Tab.HUD)
		public boolean enabled = true;

		@Option(key = "hud.x", tab = Tab.HUD, min = 0, max = 100)
		public int xPercent = 100;

		@Option(key = "hud.y", tab = Tab.HUD, min = 0, max = 100)
		public int yPercent = 68;

		@Option(key = "hud.width", tab = Tab.HUD, min = 180, max = 1200)
		public int width = 260;

		@Option(key = "hud.height", tab = Tab.HUD, min = 60, max = 600)
		public int height = 96;

		@Option(key = "hud.scale", tab = Tab.HUD, min = 0.5, max = 2.0)
		public float scale = 1.0f;

		@Option(key = "hud.opacity", tab = Tab.HUD, min = 0, max = 255)
		public int opacity = 144;

		@Option(key = "hud.background", tab = Tab.HUD, color = true)
		public int backgroundColor = 0x505050;

		@Option(key = "hud.accent", tab = Tab.HUD, color = true)
		public int accentColor = 0xFFFFFF;

		@Option(key = "hud.textShadow", tab = Tab.HUD)
		public boolean textShadow = true;

		@Option(key = "hud.maxLines", tab = Tab.HUD, min = 1, max = 60)
		public int maxLines = 6;

		@Option(key = "hud.fade", tab = Tab.HUD, min = 0, max = 120)
		public int fadeSeconds = 0;

		@Option(key = "hud.minLevel", tab = Tab.HUD)
		public LogLevel minLevel = LogLevel.INFO;

		@Option(key = "hud.onlyWhileHeld", tab = Tab.HUD)
		public boolean onlyWhileHeld = false;

		@Option(key = "hud.holdKey", tab = Tab.HUD, keybind = true)
		public int holdKey = InputConstants.KEY_LALT;

		@Option(key = "hud.autoShow", tab = Tab.HUD)
		public boolean autoShowOnWarn = true;

		@Option(key = "hud.autoShowSeconds", tab = Tab.HUD, min = 1, max = 60)
		public int autoShowSeconds = 5;

		@Option(key = "hud.title", tab = Tab.HUD)
		public boolean showTitle = false;

		@Option(key = "hud.border", tab = Tab.HUD)
		public boolean showBorder = false;

		@Option(key = "hud.showOnChat", tab = Tab.HUD)
		public boolean showOnChat = true;
	}

	public static final class Overlays {
		@Option(key = "overlays.chunkBorders", tab = Tab.OVERLAYS)
		public boolean chunkBorders = false;

		@Option(key = "overlays.chunkBorderRadius", tab = Tab.OVERLAYS, min = 1, max = 16)
		public int chunkBorderRadius = 4;

		@Option(key = "overlays.light", tab = Tab.OVERLAYS)
		public boolean lightOverlay = false;

		@Option(key = "overlays.lightRadius", tab = Tab.OVERLAYS, min = 2, max = 32)
		public int lightRadius = 12;

		@Option(key = "overlays.lightThreshold", tab = Tab.OVERLAYS, min = 0, max = 15)
		public int lightThreshold = 0;

		@Option(key = "overlays.lightRefresh", tab = Tab.OVERLAYS, min = 5, max = 400)
		public int lightRefreshTicks = 20;

		@Option(key = "overlays.hitboxes", tab = Tab.OVERLAYS)
		public boolean hitboxes = false;

		@Option(key = "overlays.entityPaths", tab = Tab.OVERLAYS)
		public boolean entityPaths = false;

		@Option(key = "overlays.entityPathLength", tab = Tab.OVERLAYS, min = 5, max = 400)
		public int entityPathLength = 40;

		@Option(key = "overlays.entityPathRange", tab = Tab.OVERLAYS, min = 4, max = 128)
		public int entityPathRange = 32;

		@Option(key = "overlays.collision", tab = Tab.OVERLAYS)
		public boolean collisionBoxes = false;

		@Option(key = "overlays.collisionRadius", tab = Tab.OVERLAYS, min = 1, max = 16)
		public int collisionRadius = 6;

		@Option(key = "overlays.blockState", tab = Tab.OVERLAYS)
		public boolean blockStateLabel = false;

		@Option(key = "overlays.structure", tab = Tab.OVERLAYS)
		public boolean structureOutlines = false;

		@Option(key = "overlays.structureRadius", tab = Tab.OVERLAYS, min = 1, max = 8)
		public int structureRadius = 2;

		@Option(key = "overlays.structureRefresh", tab = Tab.OVERLAYS, min = 20, max = 1200)
		public int structureRefreshTicks = 100;

		@Option(key = "overlays.spawnChunks", tab = Tab.OVERLAYS)
		public boolean spawnChunks = false;

		@Option(key = "overlays.entityLabels", tab = Tab.OVERLAYS)
		public boolean entityLabels = false;

		@Option(key = "overlays.lineWidth", tab = Tab.OVERLAYS, min = 0.5, max = 4.0)
		public float lineWidth = 1.0f;
	}

	public static final class Network {
		@Option(key = "network.packetLog", tab = Tab.NETWORK)
		public boolean packetLog = true;

		@Option(key = "network.packetLogSize", tab = Tab.NETWORK, min = 50, max = 10_000)
		public int packetLogSize = 500;

		@Option(key = "network.packetFilter", tab = Tab.NETWORK, text = true)
		public String packetFilter = "";

		@Option(key = "network.incoming", tab = Tab.NETWORK)
		public boolean logIncoming = true;

		@Option(key = "network.outgoing", tab = Tab.NETWORK)
		public boolean logOutgoing = true;
	}

	public static final class Performance {
		@Option(key = "performance.frameHistory", tab = Tab.PERFORMANCE, min = 60, max = 2400)
		public int frameHistory = 240;

		@Option(key = "performance.statsInterval", tab = Tab.PERFORMANCE, min = 50, max = 2000)
		public int statsIntervalMs = 250;

		@Option(key = "performance.fpsGraph", tab = Tab.PERFORMANCE)
		public boolean showFpsGraph = true;

		@Option(key = "performance.graphHeight", tab = Tab.PERFORMANCE, min = 8, max = 120)
		public int graphHeight = 28;

		@Option(key = "performance.pauseHidden", tab = Tab.PERFORMANCE)
		public boolean pauseWhenHidden = true;
	}

	public static final class Keys {
		@Option(key = "keys.openConfig", tab = Tab.KEYS, keybind = true)
		public int openConfig = InputConstants.KEY_F8;

		@Option(key = "keys.openConsole", tab = Tab.KEYS, keybind = true)
		public int openConsole = InputConstants.KEY_F9;

		@Option(key = "keys.toggleDebugHud", tab = Tab.KEYS, keybind = true)
		public int toggleDebugHud = InputConstants.KEY_F10;

		@Option(key = "keys.toggleOverlays", tab = Tab.KEYS, keybind = true)
		public int toggleOverlays = InputConstants.KEY_F7;

		@Option(key = "keys.openInspector", tab = Tab.KEYS, keybind = true)
		public int openInspector = InputConstants.KEY_F6;

		@Option(key = "keys.openPackets", tab = Tab.KEYS, keybind = true)
		public int openPackets = -1;

		@Option(key = "keys.openHudEditor", tab = Tab.KEYS, keybind = true)
		public int openHudEditor = InputConstants.KEY_H;
	}

	public static final class WidgetCfg {
		public boolean enabled = true;
		/** Negative x means "auto-stack in the default column". */
		public float x = -1.0f;
		public float y = 0.0f;
		public float scale = 1.0f;
		public boolean background = true;

		public WidgetCfg() {
		}

		public WidgetCfg(boolean enabled, float x, float y) {
			this.enabled = enabled;
			this.x = x;
			this.y = y;
		}
	}
}
