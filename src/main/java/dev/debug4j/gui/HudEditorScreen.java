package dev.debug4j.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.config.Config;
import dev.debug4j.hud.ConsoleHud;
import dev.debug4j.hud.DebugHud;
import dev.debug4j.hud.HudWidget;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Drag-and-drop HUD editor. Left-drag moves a widget, the mouse wheel scales it,
 * right-click toggles it and middle-click restores its default position.
 *
 * <p>The screen itself stays vanilla: no dark overlay, no colored chrome, just
 * the world, thin white selection boxes and the normal Minecraft buttons.
 * Disabled widgets are listed in a compact tray on the right; dragging one out
 * of the tray enables it.</p>
 */
public final class HudEditorScreen extends Screen {
	private final Screen parent;
	private final DebugHud hud = Debug4J.HUD;
	private String dragging;
	private double grabX;
	private double grabY;
	private boolean consoleDragging;
	private boolean consoleResizing;
	private double consoleGrabX;
	private double consoleGrabY;
	private ConsoleHud.Rect consoleRect;

	/**
	 * A right-button press turns into a toggle only when the mouse did not move.
	 * As soon as it moves, the same press drags the widget instead.
	 */
	private String rightCandidate;
	private boolean consoleRightCandidate;
	private boolean rightMoved;
	private double pressX;
	private double pressY;

	public HudEditorScreen(Screen parent) {
		super(Component.translatable("debug4j.editor.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(this.width - 100, 6, 92, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.button.save"), b -> {
			Debug4J.CONFIG.saveNow();
			Debug4J.feedback(Component.translatable("debug4j.message.saved"));
		}).bounds(this.width - 196, 6, 92, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.button.reset_layout"), b -> {
			hud.resetLayout();
			Debug4J.CONFIG.markDirty();
		}).bounds(this.width - 292, 6, 92, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		hud.render(graphics, true);
		// The console preview is drawn after the tray so it stays visible and
		// can always be grabbed by its title bar.
		consoleRect = Debug4J.CONSOLE_HUD.rect(graphics);
		Debug4J.CONSOLE_HUD.renderEditor(graphics);

		Config config = Debug4J.CONFIG.get();
		for (DebugHud.Rect rect : hud.rects().values()) {
			HudWidget widget = hud.widget(rect.id());
			if (widget == null) continue;
			Config.WidgetCfg cfg = config.widgets.get(widget.id);
			boolean enabled = cfg == null || cfg.enabled;
			int color = enabled ? 0xB0FFFFFF : 0x60FFFFFF;
			if (rect.id().equals(dragging)) color = 0xFFFFFFFF;
			outline(graphics, rect.x(), rect.y(), rect.width(), rect.height(), color);
		}

		int consoleColor = config.hud.enabled ? 0xB0FFFFFF : 0x60FFFFFF;
		if (consoleDragging || consoleResizing) consoleColor = 0xFFFFFFFF;
		outline(graphics, consoleRect.x(), consoleRect.y(), consoleRect.width(), consoleRect.height(), consoleColor);
		graphics.fill(consoleRect.x() + consoleRect.width() - 6, consoleRect.y() + consoleRect.height() - 6,
				consoleRect.x() + consoleRect.width(), consoleRect.y() + consoleRect.height(), consoleColor);

		DebugHud.Rect hovered = hud.rectAt(mouseX, mouseY);
		if (hovered != null && dragging == null) {
			HudWidget widget = hud.widget(hovered.id());
			if (widget != null) {
				Config.WidgetCfg cfg = config.widgets.get(widget.id);
				String state = cfg == null || cfg.enabled ? "on" : "off";
				String text = DebugHud.titleOf(widget) + "  [" + state + "]  scale "
						+ TextUtil.fmt(cfg == null ? 1 : cfg.scale, 2);
				graphics.setTooltipForNextFrame(this.font, Component.literal(text), mouseX, mouseY);
			}
		}

		// Vanilla-style footer strip so the hint stays readable over the world.
		graphics.fill(0, this.height - 26, this.width, this.height, 0x80000000);
		graphics.text(this.font, Component.translatable("debug4j.editor.count", hud.widgets().size()).getString(),
				6, this.height - 22, 0xFFFFFFFF, false);
		String hint = TextUtil.truncateToWidth(this.font,
				Component.translatable("debug4j.editor.hint").getString(), this.width - 12);
		graphics.text(this.font, hint, 6, this.height - 11, 0xFFA0A0A0, false);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
		graphics.fill(x - 1, y - 1, x + width + 1, y, color);
		graphics.fill(x - 1, y + height, x + width + 1, y + height + 1, color);
		graphics.fill(x - 1, y, x, y + height, color);
		graphics.fill(x + width, y, x + width + 1, y + height, color);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// Freeze the tight default column so a drag never reflows the other widgets.
		hud.captureEnabledLayout(this.width, this.height);
		pressX = event.x();
		pressY = event.y();
		rightMoved = false;
		rightCandidate = null;
		consoleRightCandidate = false;

		int button = event.button();
		// Both mouse buttons move things; a right press that never moves is a
		// toggle instead (handled in mouseReleased).
		boolean moveButton = button == InputConstants.MOUSE_BUTTON_LEFT
				|| button == InputConstants.MOUSE_BUTTON_RIGHT;

		if (consoleRect != null) {
			boolean inTitle = event.x() >= consoleRect.x() && event.x() <= consoleRect.x() + consoleRect.width()
					&& event.y() >= consoleRect.y() && event.y() <= consoleRect.y() + 14;
			boolean inCorner = event.x() >= consoleRect.x() + consoleRect.width() - 12
					&& event.x() <= consoleRect.x() + consoleRect.width()
					&& event.y() >= consoleRect.y() + consoleRect.height() - 12
					&& event.y() <= consoleRect.y() + consoleRect.height();
			Config.Hud hudCfg = Debug4J.CONFIG.get().hud;
			if (moveButton && inCorner) {
				consoleResizing = true;
				rightMoved = true; // resizing is never a click
				setDragging(true);
				return true;
			}
			if (moveButton && inTitle) {
				consoleDragging = true;
				consoleGrabX = event.x() - consoleRect.x();
				consoleGrabY = event.y() - consoleRect.y();
				consoleRightCandidate = button == InputConstants.MOUSE_BUTTON_RIGHT;
				setDragging(true);
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_MIDDLE && inTitle) {
				hudCfg.xPercent = 100;
				hudCfg.yPercent = 68;
				hudCfg.width = 260;
				hudCfg.height = 96;
				hudCfg.scale = 1.0f;
				Debug4J.CONFIG.markDirty();
				return true;
			}
		}

		DebugHud.Rect rect = hud.rectAt(event.x(), event.y());
		if (rect != null) {
			HudWidget widget = hud.widget(rect.id());
			if (widget == null) return true;
			Config config = Debug4J.CONFIG.get();
			Config.WidgetCfg cfg = hud.cfgFor(config, widget, hud.widgets().indexOf(widget));
			if (moveButton) {
				boolean wasEnabled = cfg.enabled;
				if (!wasEnabled) {
					// Picking up a tray entry switches it on in one go.
					cfg.enabled = true;
					Debug4J.CONFIG.markDirty();
				}
				dragging = rect.id();
				grabX = event.x() - rect.x();
				grabY = event.y() - rect.y();
				if (button == InputConstants.MOUSE_BUTTON_RIGHT && wasEnabled) rightCandidate = rect.id();
				setDragging(true);
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_MIDDLE) {
				// Back to the default column, keeping the toggle state.
				cfg.x = -1.0f;
				cfg.y = 0.0f;
				cfg.scale = 1.0f;
				Debug4J.CONFIG.markDirty();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		// Any real movement cancels the "right click to toggle" interpretation.
		if (Math.abs(event.x() - pressX) + Math.abs(event.y() - pressY) > 3) rightMoved = true;
		if (consoleDragging && consoleRect != null) {
			Config.Hud hudCfg = Debug4J.CONFIG.get().hud;
			double x = event.x() - consoleGrabX;
			double y = event.y() - consoleGrabY;
			double maxX = Math.max(1, this.width - consoleRect.width());
			double maxY = Math.max(1, this.height - consoleRect.height());
			hudCfg.xPercent = (int) Math.round(Math.max(0, Math.min(1, x / maxX)) * 100);
			hudCfg.yPercent = (int) Math.round(Math.max(0, Math.min(1, y / maxY)) * 100);
			Debug4J.CONFIG.markDirty();
			return true;
		}
		if (consoleResizing && consoleRect != null) {
			Config.Hud hudCfg = Debug4J.CONFIG.get().hud;
			float scale = Math.max(0.5f, Math.min(2.0f, hudCfg.scale));
			int newWidth = (int) Math.round((event.x() - consoleRect.x()) / scale);
			int newHeight = (int) Math.round((event.y() - consoleRect.y()) / scale);
			hudCfg.width = Math.max(180, Math.min(1200, newWidth));
			hudCfg.height = Math.max(60, Math.min(600, newHeight));
			Debug4J.CONFIG.markDirty();
			return true;
		}
		if (dragging != null) {
			HudWidget widget = hud.widget(dragging);
			DebugHud.Rect rect = hud.rects().get(dragging);
			if (widget != null) {
				Config config = Debug4J.CONFIG.get();
				Config.WidgetCfg cfg = hud.cfgFor(config, widget, hud.widgets().indexOf(widget));
				double x = event.x() - grabX;
				double y = event.y() - grabY;
				double maxX = Math.max(1, this.width - (rect == null ? 0 : rect.width()));
				double maxY = Math.max(1, this.height - (rect == null ? 0 : rect.height()));
				x = Math.max(0, Math.min(maxX, x));
				y = Math.max(0, Math.min(maxY, y));
				cfg.x = (float) (x / this.width);
				cfg.y = (float) (y / this.height);
				Debug4J.CONFIG.markDirty();
			}
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean handled = consoleDragging || consoleResizing || dragging != null
				|| consoleRightCandidate || rightCandidate != null;

		// Right click without movement toggles the element under the cursor.
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && !rightMoved) {
			if (consoleRightCandidate) {
				Config.Hud hudCfg = Debug4J.CONFIG.get().hud;
				hudCfg.enabled = !hudCfg.enabled;
				Debug4J.CONFIG.markDirty();
			} else if (rightCandidate != null) {
				HudWidget widget = hud.widget(rightCandidate);
				if (widget != null) {
					Config config = Debug4J.CONFIG.get();
					Config.WidgetCfg cfg = hud.cfgFor(config, widget, hud.widgets().indexOf(widget));
					cfg.enabled = !cfg.enabled;
					Debug4J.CONFIG.markDirty();
				}
			}
		}

		if (handled) {
			consoleDragging = false;
			consoleResizing = false;
			dragging = null;
			consoleRightCandidate = false;
			rightCandidate = null;
			setDragging(false);
			Debug4J.CONFIG.saveNow();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (hud.scrollTray(scrollY, mouseX, mouseY, this.width, this.height)) return true;
		if (consoleRect != null && mouseX >= consoleRect.x() && mouseX <= consoleRect.x() + consoleRect.width()
				&& mouseY >= consoleRect.y() && mouseY <= consoleRect.y() + 14) {
			Config.Hud hudCfg = Debug4J.CONFIG.get().hud;
			hudCfg.scale = (float) Math.max(0.5, Math.min(2.0, hudCfg.scale + scrollY * 0.1));
			Debug4J.CONFIG.markDirty();
			return true;
		}
		DebugHud.Rect rect = hud.rectAt(mouseX, mouseY);
		if (rect != null) {
			HudWidget widget = hud.widget(rect.id());
			if (widget != null) {
				Config config = Debug4J.CONFIG.get();
				Config.WidgetCfg cfg = hud.cfgFor(config, widget, hud.widgets().indexOf(widget));
				cfg.scale = (float) Math.max(0.4, Math.min(2.5, cfg.scale + scrollY * 0.1));
				Debug4J.CONFIG.markDirty();
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void onClose() {
		Debug4J.CONFIG.saveNow();
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
