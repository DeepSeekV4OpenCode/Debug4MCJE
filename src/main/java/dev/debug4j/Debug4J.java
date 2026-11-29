package dev.debug4j;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.config.Config;
import dev.debug4j.config.ConfigManager;
import dev.debug4j.gui.ConsoleScreen;
import dev.debug4j.gui.Debug4JScreen;
import dev.debug4j.gui.HudEditorScreen;
import dev.debug4j.gui.InspectorScreen;
import dev.debug4j.gui.PacketLogScreen;
import dev.debug4j.hud.ConsoleHud;
import dev.debug4j.hud.DebugHud;
import dev.debug4j.log.LogBuffer;
import dev.debug4j.log.LogSource;
import dev.debug4j.log.LogTailer;
import dev.debug4j.overlay.OverlayRenderer;
import dev.debug4j.util.ClientStats;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Entry point of Debug4MCJE. Everything is client-side: the mod never registers
 * blocks, items, packets or commands on the server, so it works on any server
 * and in singleplayer without installing anything on the other side.
 */
public final class Debug4J implements ClientModInitializer {
	public static final String MOD_ID = "debug4mcje";
	public static final String MOD_NAME = "Debug4MCJE";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

	public static ConfigManager CONFIG;
	public static LogBuffer LOGS;
	public static ClientStats STATS;
	public static DebugHud HUD;
	public static ConsoleHud CONSOLE_HUD;
	public static OverlayRenderer OVERLAYS;

	private static KeyMapping keyConfig;
	private static KeyMapping keyConsole;
	private static KeyMapping keyToggleHud;
	private static KeyMapping keyToggleOverlays;
	private static KeyMapping keyInspector;
	private static KeyMapping keyPackets;
	private static KeyMapping keyHudEditor;

	/** Wall-clock time of the most recent chat message, used by the console HUD. */
	private static volatile long lastChatTime;

	/**
	 * Vanilla loads {@code options.txt} after the mod initializer ran, which can
	 * overwrite the key codes we took from our own config. The first client tick
	 * happens after that, so the bindings are pushed once more there.
	 */
	private static boolean keysAppliedAfterLoad;

	@Override
	public void onInitializeClient() {
		LOGS = new LogBuffer(4000);
		STATS = ClientStats.get();
		HUD = new DebugHud();
		CONSOLE_HUD = new ConsoleHud();
		OVERLAYS = new OverlayRenderer();

		CONFIG = new ConfigManager();
		CONFIG.load();

		LogTailer.start();
		registerKeyMappings();
		applyKeys();

		HudElementRegistry.addLast(id("debug_hud"), HUD);
		HudElementRegistry.addLast(id("console_hud"), CONSOLE_HUD);
		LevelRenderEvents.END_MAIN.register(OVERLAYS::render);

		ClientTickEvents.END_CLIENT_TICK.register(Debug4J::onEndTick);

		// Chat is only mirrored into the local log buffer; nothing is sent anywhere.
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (overlay) return;
			lastChatTime = System.currentTimeMillis();
			Config config = CONFIG.get();
			if (config.console.chatMessages) {
				LOGS.addChat(message.getString());
			}
		});
		ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
			lastChatTime = System.currentTimeMillis();
			Config config = CONFIG.get();
			if (config.console.chatMessages) {
				LOGS.add(new dev.debug4j.log.LogEntry(System.currentTimeMillis(), dev.debug4j.log.LogLevel.INFO,
						"chat", "Chat", message.getString(), LogSource.CHAT));
			}
		});

		if (CONFIG.get().general.welcomeMessage) {
			feedback(Component.translatable("debug4j.message.ready",
					keyConfig == null ? "F8" : keyConfig.getTranslatedKeyMessage()));
		}
		if (CONFIG.get().general.safetyNotice) {
			LOGGER.info("Debug4J is client-side only. Overlays use data the vanilla client already knows.");
		}
	}

	private static void registerKeyMappings() {
		KeyMapping.Category category = KeyMapping.Category.register(id("debug4j"));
		Config.Keys keys = CONFIG.get().keys;
		keyConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.debug4j.config", InputConstants.Type.KEYBOARD, keys.openConfig, category));
		keyConsole = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.debug4j.console", InputConstants.Type.KEYBOARD, keys.openConsole, category));
		keyToggleHud = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.debug4j.hud", InputConstants.Type.KEYBOARD, keys.toggleDebugHud, category));
		keyToggleOverlays = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.debug4j.overlays", InputConstants.Type.KEYBOARD, keys.toggleOverlays, category));
		keyInspector = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.debug4j.inspector", InputConstants.Type.KEYBOARD, keys.openInspector, category));
		keyPackets = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.debug4j.packets", InputConstants.Type.KEYBOARD, keys.openPackets, category));
		keyHudEditor = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.debug4j.hud_editor", InputConstants.Type.KEYBOARD, keys.openHudEditor, category));
	}

	/** Pushes the configured key codes into the vanilla key bindings. */
	public static void applyKeys() {
		Config.Keys keys = CONFIG.get().keys;
		setKey(keyConfig, keys.openConfig);
		setKey(keyConsole, keys.openConsole);
		setKey(keyToggleHud, keys.toggleDebugHud);
		setKey(keyToggleOverlays, keys.toggleOverlays);
		setKey(keyInspector, keys.openInspector);
		setKey(keyPackets, keys.openPackets);
		setKey(keyHudEditor, keys.openHudEditor);
	}

	private static void setKey(KeyMapping mapping, int code) {
		if (mapping == null) return;
		mapping.setKey(code < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYBOARD.getOrCreate(code));
	}

	private static void onEndTick(Minecraft client) {
		if (!keysAppliedAfterLoad) {
			keysAppliedAfterLoad = true;
			applyKeys();
		}
		if (CONFIG != null) CONFIG.tick();
		STATS.setHistorySize(CONFIG.get().performance.frameHistory);
		STATS.setPacketLimit(CONFIG.get().network.packetLogSize);
		OVERLAYS.tick(client);

		boolean inWorld = client.level != null && client.player != null;
		while (keyConfig.consumeClick()) {
			client.gui.setScreen(new Debug4JScreen(client.gui.screen()));
		}
		while (keyConsole.consumeClick()) {
			client.gui.setScreen(new ConsoleScreen(client.gui.screen()));
		}
		while (keyToggleHud.consumeClick()) {
			Config config = CONFIG.get();
			config.general.debugHudEnabled = !config.general.debugHudEnabled;
			CONFIG.markDirty();
			feedback(Component.translatable(config.general.debugHudEnabled
					? "debug4j.message.hud_on" : "debug4j.message.hud_off"));
		}
		while (keyToggleOverlays.consumeClick()) {
			Config.Overlays overlays = CONFIG.get().overlays;
			boolean enable = !(overlays.chunkBorders || overlays.lightOverlay || overlays.hitboxes
					|| overlays.entityPaths || overlays.collisionBoxes || overlays.blockStateLabel);
			overlays.chunkBorders = enable;
			overlays.lightOverlay = enable;
			overlays.hitboxes = enable;
			overlays.entityPaths = enable;
			overlays.collisionBoxes = enable;
			CONFIG.markDirty();
			feedback(Component.translatable(enable ? "debug4j.message.overlays_on" : "debug4j.message.overlays_off"));
		}
		while (keyInspector.consumeClick()) {
			if (inWorld) client.gui.setScreen(new InspectorScreen(client.gui.screen()));
		}
		while (keyPackets.consumeClick()) {
			client.gui.setScreen(new PacketLogScreen(client.gui.screen()));
		}
		while (keyHudEditor.consumeClick()) {
			client.gui.setScreen(new HudEditorScreen(client.gui.screen()));
		}
	}

	/** Sends a client-side chat line, used for short feedback messages. */
	public static void feedback(Component message) {
		Minecraft client = Minecraft.getInstance();
		if (!CONFIG.get().general.chatFeedback || client.gui == null) return;
		client.gui.chatListener().handleSystemMessage(message, false);
	}

	public static long lastChatTime() {
		return lastChatTime;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** All registered key bindings, used by the keybind tab and the HUD editor. */
	public static List<KeyMapping> keyMappings() {
		List<KeyMapping> list = new ArrayList<>(7);
		list.add(keyConfig);
		list.add(keyConsole);
		list.add(keyToggleHud);
		list.add(keyToggleOverlays);
		list.add(keyInspector);
		list.add(keyPackets);
		list.add(keyHudEditor);
		return list;
	}
}
