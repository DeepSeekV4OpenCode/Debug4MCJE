package dev.debug4j.hud;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.config.Config;
import dev.debug4j.log.LogEntry;
import dev.debug4j.log.LogFilter;
import dev.debug4j.log.LogLevel;
import dev.debug4j.log.LogSource;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Compact in-game console overlay. It renders the tail of the local log buffer
 * and can appear automatically after warnings or chat messages.
 */
public final class ConsoleHud implements net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement {
	private final Minecraft client = Minecraft.getInstance();
	private final LogFilter filter = new LogFilter();
	private List<LogEntry> cached = List.of();
	private long cachedVersion = -1;
	private String cachedSignature = "";

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		render(graphics);
	}

	/** Screen-space bounds of the console panel, used by the HUD editor. */
	public Rect rect(GuiGraphicsExtractor graphics) {
		Config.Hud hud = Debug4J.CONFIG.get().hud;
		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		float scale = Math.max(0.5f, Math.min(2.0f, hud.scale));
		int width = Math.round(Math.min(hud.width, screenWidth / scale - 4) * scale);
		int height = Math.round(Math.min(hud.height, screenHeight / scale - 4) * scale);
		int x = Math.round(hud.xPercent / 100.0f * (screenWidth - width));
		int y = Math.round(hud.yPercent / 100.0f * (screenHeight - height));
		return new Rect(x, y, width, height);
	}

	public record Rect(int x, int y, int width, int height) {
		public boolean contains(double mx, double my) {
			return mx >= x && my >= y && mx <= x + width && my <= y + height;
		}
	}

	public void render(GuiGraphicsExtractor graphics) {
		render(graphics, false);
	}

	/** Editor preview: a plain labelled panel instead of live log lines. */
	public void renderEditor(GuiGraphicsExtractor graphics) {
		Config config = Debug4J.CONFIG.get();
		if (!config.general.enabled) return;
		Rect rect = rect(graphics);
		int alpha = Math.max(40, Math.min(255, config.hud.opacity));
		graphics.fill(rect.x(), rect.y(), rect.x() + rect.width(), rect.y() + rect.height(),
				TextUtil.withAlpha(config.hud.backgroundColor, alpha));
		graphics.text(client.font, net.minecraft.network.chat.Component.translatable("debug4j.console.title")
				.getString(), rect.x() + 3, rect.y() + 3, 0xFFFFFFFF, true);
		graphics.text(client.font, net.minecraft.network.chat.Component.translatable("debug4j.editor.console_hint")
				.getString(), rect.x() + 3, rect.y() + 3 + client.font.lineHeight + 1, 0xFFA0A0A0, false);
	}

	private void render(GuiGraphicsExtractor graphics, boolean force) {
		Config config = Debug4J.CONFIG.get();
		if (!config.general.enabled || Debug4J.LOGS == null) return;
		// HUD elements render after screens in 26.3; hide the overlay while a
		// screen is open so it cannot bleed through the menu background.
		if (!force && client.gui.screen() != null) return;

		Config.Hud hud = config.hud;
		long now = System.currentTimeMillis();
		boolean recentWarning = hud.autoShowOnWarn
				&& Debug4J.LOGS.lastWarningTime() > 0
				&& now - Debug4J.LOGS.lastWarningTime() < hud.autoShowSeconds * 1000L;
		boolean recentChat = hud.showOnChat
				&& Debug4J.lastChatTime() > 0
				&& now - Debug4J.lastChatTime() < hud.autoShowSeconds * 1000L;

		if (!force && !hud.enabled && !recentWarning && !recentChat) return;
		if (hud.onlyWhileHeld && !InputConstants.isKeyDown(hud.holdKey)) return;

		List<LogEntry> entries = entries(config);
		if (entries.isEmpty()) return;

		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		float scale = Math.max(0.5f, Math.min(2.0f, hud.scale));
		int width = Math.round(Math.min(hud.width, screenWidth / scale - 4) * scale);
		int height = Math.round(Math.min(hud.height, screenHeight / scale - 4) * scale);
		int x = Math.round(hud.xPercent / 100.0f * (screenWidth - width));
		int y = Math.round(hud.yPercent / 100.0f * (screenHeight - height));

		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);

		int unscaledWidth = Math.round(width / scale);
		int unscaledHeight = Math.round(height / scale);
		int alpha = Math.max(0, Math.min(255, hud.opacity));
		graphics.fill(0, 0, unscaledWidth, unscaledHeight, TextUtil.withAlpha(hud.backgroundColor, alpha));
		if (hud.showBorder) {
			int border = TextUtil.withAlpha(hud.accentColor, Math.max(alpha, 160));
			graphics.fill(0, 0, unscaledWidth, 1, border);
			graphics.fill(0, unscaledHeight - 1, unscaledWidth, unscaledHeight, border);
			graphics.fill(0, 0, 1, unscaledHeight, border);
			graphics.fill(unscaledWidth - 1, 0, unscaledWidth, unscaledHeight, border);
		}

		int contentTop = 2;
		if (hud.showTitle) {
			graphics.text(client.font, net.minecraft.network.chat.Component.translatable("debug4j.console.title").getString()
					+ "  " + entries.size(), 2, 2, 0xFFFFFFFF, hud.textShadow);
			contentTop = 3 + client.font.lineHeight;
		}

		int lineHeight = client.font.lineHeight + 1;
		int available = unscaledHeight - contentTop - 3;
		int maxLines = Math.max(1, Math.min(hud.maxLines, available / lineHeight));
		int start = Math.max(0, entries.size() - maxLines);
		int lineY = contentTop + 1;
		int maxWidth = unscaledWidth - 4;
		for (int i = start; i < entries.size(); i++) {
			LogEntry entry = entries.get(i);
			int entryAlpha = alpha;
			if (hud.fadeSeconds > 0) {
				long age = now - entry.time();
				float fade = 1.0f - age / (hud.fadeSeconds * 1000.0f);
				if (fade <= 0) continue;
				entryAlpha = Math.min(alpha, Math.round(255 * fade));
			}
			String text = entry.format(config.console);
			text = TextUtil.truncateToWidth(client.font, text, maxWidth);
			int color = entry.level().color;
			if (entry.source() == LogSource.CHAT) color = 0xFFFFFFFF;
			graphics.text(client.font, text, 2, lineY, TextUtil.withAlpha(color, Math.max(entryAlpha, 40)), hud.textShadow);
			lineY += lineHeight;
		}
		pose.popMatrix();
	}

	private List<LogEntry> entries(Config config) {
		Config.Console console = config.console;
		String signature = console.levelTrace + "/" + console.levelDebug + "/" + console.levelInfo + "/"
				+ console.levelWarn + "/" + console.levelError + "/" + console.levelFatal + "/"
				+ config.hud.minLevel + "/" + console.showTimestamps + "/" + console.showLevel + "/"
				+ console.showThread + "/" + console.showLogger + "/" + config.hud.maxLines + "/"
				+ console.integratedServer + "/" + console.fullLog;
		long version = Debug4J.LOGS.version();
		if (version == cachedVersion && signature.equals(cachedSignature)) return cached;

		if (console.fullLog) {
			// Full-log mode: no level or source filtering, just the newest lines.
			cached = Debug4J.LOGS.snapshotTail(400);
			cachedVersion = version;
			cachedSignature = signature;
			return cached;
		}

		EnumSet<LogLevel> levels = EnumSet.noneOf(LogLevel.class);
		if (console.levelTrace) levels.add(LogLevel.TRACE);
		if (console.levelDebug) levels.add(LogLevel.DEBUG);
		if (console.levelInfo) levels.add(LogLevel.INFO);
		if (console.levelWarn) levels.add(LogLevel.WARN);
		if (console.levelError) levels.add(LogLevel.ERROR);
		if (console.levelFatal) levels.add(LogLevel.FATAL);
		levels.removeIf(level -> !level.atLeast(config.hud.minLevel));

		filter.levels = levels;
		filter.query = "";
		filter.logger = "";
		filter.thread = "";
		filter.includeIntegratedServer = console.integratedServer;
		filter.source = null;
		filter.regex = false;
		filter.caseSensitive = false;
		filter.prepare();

		List<LogEntry> all = Debug4J.LOGS.snapshot();
		List<LogEntry> selected = new ArrayList<>();
		for (LogEntry entry : all) {
			if (filter.test(entry)) selected.add(entry);
		}
		if (selected.size() > 400) {
			selected = new ArrayList<>(selected.subList(selected.size() - 400, selected.size()));
		}
		cached = selected;
		cachedVersion = version;
		cachedSignature = signature;
		return cached;
	}
}
