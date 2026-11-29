package dev.debug4j.hud;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.config.Config;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The modular debug HUD. Every widget is independent: it can be toggled, moved
 * and scaled from the options screen or the drag-and-drop editor.
 *
 * <p>The default look deliberately matches the vanilla debug screen: plain
 * white text with a shadow on a translucent gray background, stacked in a
 * single column in the top-left corner. No titles, borders or accent colors
 * are drawn unless the player explicitly enables them.</p>
 */
public final class DebugHud implements net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement {
	public record Rect(String id, int x, int y, int width, int height) {
		public boolean contains(double mx, double my) {
			return mx >= x && my >= y && mx <= x + width && my <= y + height;
		}
	}

	/** Vanilla-debug-like default selection: a short, readable left column. */
	private static final Set<String> DEFAULT_ON = Set.of(
			"fps", "tick", "position", "ping", "memory", "chunks", "entities", "dimension", "biome");

	private static final int TRAY_WIDTH = 112;
	private static final int TRAY_TOP = 32;
	private static final int TRAY_BOTTOM_MARGIN = 30;

	private final Minecraft client = Minecraft.getInstance();
	private final List<HudWidget> widgets = new ArrayList<>();
	private final Map<String, Rect> rects = new LinkedHashMap<>();
	private long lastRender;
	private int trayScroll;
	private int trayMaxScroll;

	public DebugHud() {
		PerformanceWidgets.addAll(widgets);
		WorldWidgets.addAll(widgets);
		MiscWidgets.addAll(widgets);
	}

	public List<HudWidget> widgets() {
		return widgets;
	}

	public Map<String, Rect> rects() {
		return rects;
	}

	public Rect rectAt(double mouseX, double mouseY) {
		for (Rect rect : rects.values()) {
			if (rect.contains(mouseX, mouseY)) return rect;
		}
		return null;
	}

	public HudWidget widget(String id) {
		for (HudWidget widget : widgets) {
			if (widget.id.equals(id)) return widget;
		}
		return null;
	}

	public void invalidate() {
		rects.clear();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		// Sampling happens before the enabled check so FPS history is warm as soon
		// as the player switches the HUD on. It is a single nanoTime call per frame.
		Debug4J.STATS.sampleFrame(client);
		render(graphics, false);
	}

	/** Shared by the normal HUD pass and the editor preview. */
	public void render(GuiGraphicsExtractor graphics, boolean editor) {
		Config config = Debug4J.CONFIG.get();
		if (!config.general.enabled) return;
		if (!editor && !config.general.debugHudEnabled) return;
		// Screens are drawn after HUD elements in 26.3, so an open screen would
		// otherwise show the live HUD on top of its background.
		if (!editor && client.gui.screen() != null) return;
		if (!editor && config.hud.onlyWhileHeld && !InputConstants.isKeyDown(config.hud.holdKey)) return;

		lastRender = System.currentTimeMillis();
		rects.clear();
		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		int autoY = 2;

		int trayRow = client.font.lineHeight + 1;
		int trayX = Math.max(0, screenWidth - TRAY_WIDTH - 4);
		int trayBottom = screenHeight - TRAY_BOTTOM_MARGIN;
		int trayEntries = 0;
		if (editor) {
			for (HudWidget widget : widgets) {
				if (!cfgFor(config, widget, 0).enabled) trayEntries++;
			}
		}
		trayMaxScroll = Math.max(0, trayEntries * trayRow - Math.max(trayRow, trayBottom - TRAY_TOP));
		trayScroll = Math.max(0, Math.min(trayMaxScroll, trayScroll));
		int trayY = TRAY_TOP - trayScroll;

		int index = 0;
		for (HudWidget widget : widgets) {
			Config.WidgetCfg cfg = cfgFor(config, widget, index++);
			if (!editor && !cfg.enabled) continue;

			// Disabled widgets are shown as compact name rows in a side tray while
			// editing, so the main column stays exactly as it looks in game.
			boolean tray = editor && !cfg.enabled;
			List<String> lines;
			if (tray) {
				lines = List.of(titleOf(widget));
			} else {
				lines = widget.lines();
				if (lines.isEmpty()) continue;
			}

			float scale = tray ? 1.0f : Math.max(0.4f, Math.min(2.5f, cfg.scale));
			int lineHeight = client.font.lineHeight;
			int graphHeight = tray ? 0 : widget.graphHeight();
			int textWidth = 0;
			for (String line : lines) textWidth = Math.max(textWidth, client.font.width(line));
			if (!tray && config.hud.showTitle) {
				textWidth = Math.max(textWidth, client.font.width(titleOf(widget)));
			}

			// Vanilla debug lines only have one pixel of padding around the text.
			int width = tray ? TRAY_WIDTH : textWidth + 2;
			int height = tray ? trayRow : lines.size() * lineHeight + 2;
			if (!tray && config.hud.showTitle) height += lineHeight;
			if (graphHeight > 0) height += graphHeight + 2;

			int x;
			int y;
			if (tray) {
				x = trayX;
				y = trayY;
				trayY += trayRow;
				if (y < TRAY_TOP || y + trayRow > trayBottom) continue;
			} else if (cfg.x < 0) {
				x = 2;
				y = autoY;
			} else {
				x = Math.round(cfg.x * screenWidth);
				y = Math.round(cfg.y * screenHeight);
			}
			x = Math.max(0, Math.min(screenWidth - Math.round(width * scale), x));
			y = Math.max(0, Math.min(screenHeight - Math.round(height * scale), y));

			var pose = graphics.pose();
			pose.pushMatrix();
			pose.translate(x, y);
			pose.scale(scale, scale);

			int alpha = Math.max(0, Math.min(255, config.hud.opacity));
			if (tray) {
				graphics.fill(0, 0, width, height, 0xC0000000);
			} else if (cfg.background) {
				graphics.fill(0, 0, width, height, TextUtil.withAlpha(config.hud.backgroundColor, alpha));
			}
			if (!tray && config.hud.showBorder) {
				int border = TextUtil.withAlpha(config.hud.accentColor, Math.max(alpha, 160));
				graphics.fill(0, 0, width, 1, border);
				graphics.fill(0, height - 1, width, height, border);
				graphics.fill(0, 0, 1, height, border);
				graphics.fill(width - 1, 0, width, height, border);
			}

			int textColor = tray ? 0xFFE0E0E0 : 0xFFFFFFFF;
			int lineY = 1;
			if (!tray && config.hud.showTitle) {
				graphics.text(client.font, titleOf(widget), 1, lineY, textColor, config.hud.textShadow);
				lineY += lineHeight;
			}
			for (String line : lines) {
				String shown = tray ? TextUtil.truncateToWidth(client.font, line, width - 6) : line;
				graphics.text(client.font, shown, tray ? 3 : 1, lineY, textColor, config.hud.textShadow);
				lineY += lineHeight;
			}
			if (graphHeight > 0) {
				widget.renderGraph(graphics, 1, lineY + 1, width - 2, graphHeight);
			}
			pose.popMatrix();

			rects.put(widget.id, new Rect(widget.id, x, y, Math.round(width * scale), Math.round(height * scale)));
			if (!tray && cfg.x < 0) {
				autoY += Math.round(height * scale);
			}
		}
	}

	/**
	 * Scrolls the disabled-widget tray in the editor. Returns {@code true} when
	 * the mouse was over the tray, so the editor can stop scaling widgets.
	 */
	public boolean scrollTray(double scrollY, double mouseX, double mouseY, int screenWidth, int screenHeight) {
		if (scrollY == 0 || trayMaxScroll <= 0) return false;
		if (mouseX < screenWidth - TRAY_WIDTH - 4 || mouseX > screenWidth
				|| mouseY < TRAY_TOP || mouseY > screenHeight - TRAY_BOTTOM_MARGIN) return false;
		int step = client.font.lineHeight + 1;
		trayScroll = Math.max(0, Math.min(trayMaxScroll,
				trayScroll + (scrollY > 0 ? step : -step)));
		return true;
	}

	/**
	 * Freezes the current auto-stacked positions of all enabled widgets. The HUD
	 * editor calls this before a drag so moving one widget does not reflow the
	 * rest of the column.
	 */
	public void captureEnabledLayout(int screenWidth, int screenHeight) {
		Config config = Debug4J.CONFIG.get();
		boolean changed = false;
		for (Rect rect : rects.values()) {
			HudWidget widget = widget(rect.id());
			if (widget == null) continue;
			Config.WidgetCfg cfg = config.widgets.get(widget.id);
			if (cfg == null || !cfg.enabled || cfg.x >= 0) continue;
			cfg.x = rect.x() / (float) Math.max(1, screenWidth);
			cfg.y = rect.y() / (float) Math.max(1, screenHeight);
			changed = true;
		}
		if (changed) Debug4J.CONFIG.markDirty();
	}

	public Config.WidgetCfg cfgFor(Config config, HudWidget widget, int index) {
		Config.WidgetCfg cfg = config.widgets.get(widget.id);
		if (cfg != null) return cfg;
		cfg = new Config.WidgetCfg();
		cfg.enabled = DEFAULT_ON.contains(widget.id);
		cfg.scale = 1.0f;
		cfg.x = -1.0f;
		cfg.y = 0.0f;
		config.widgets.put(widget.id, cfg);
		return cfg;
	}

	public void resetLayout() {
		Config config = Debug4J.CONFIG.get();
		config.widgets.clear();
		invalidate();
	}

	/** Title used by the editor and the widget list. */
	public static String titleOf(HudWidget widget) {
		return Component.translatable(widget.titleKey).getString();
	}

	public long lastRender() {
		return lastRender;
	}
}
