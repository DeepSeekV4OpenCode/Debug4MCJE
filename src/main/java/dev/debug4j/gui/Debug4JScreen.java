package dev.debug4j.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.config.Config;
import dev.debug4j.config.ConfigSchema;
import dev.debug4j.config.Tab;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Tabbed options screen. Options are generated from {@code @Option} fields, so
 * every setting is visible, searchable and resettable without extra GUI code.
 */
public final class Debug4JScreen extends Screen {
	private static final int SIDEBAR = 108;
	private static final int ROW_HEIGHT = 28;

	private final Screen parent;
	private Tab tab = Tab.GENERAL;
	private int scroll;
	private int maxScroll;
	private final List<UiRow> rows = new ArrayList<>();
	private String profileNameValue = "";

	private int contentX() {
		return SIDEBAR + 10;
	}

	private int contentY() {
		return 34;
	}

	private int contentWidth() {
		return this.width - contentX() - 10;
	}

	private int contentHeight() {
		return this.height - contentY() - 22;
	}

	private int listTop() {
		return contentY() + 30;
	}

	private int listBottom() {
		return contentY() + contentHeight() - 34;
	}

	public Debug4JScreen(Screen parent) {
		super(Component.translatable("debug4j.screen.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		rows.clear();
		buildTabs();
		if (tab == Tab.PROFILES) {
			buildProfiles();
		} else {
			buildOptions();
		}
		buildFooter();
	}

	private void buildTabs() {
		int x = 8;
		int y = 40;
		int width = SIDEBAR - 16;
		for (Tab candidate : Tab.values()) {
			String name = Component.translatable("debug4j.tab." + candidate.key).getString();
			String label = (candidate == tab ? "§l" : "§r") + name;
			Button button = Button.builder(Component.literal(label), b -> {
				tab = candidate;
				scroll = 0;
				rebuildWidgets();
			}).bounds(x, y, width, 20).build();
			// A disabled button is the standard vanilla way to mark the active tab.
			button.active = candidate != tab;
			addRenderableWidget(button);
			y += 23;
		}
	}

	private void buildOptions() {
		Config config = Debug4J.CONFIG.get();
		List<ConfigSchema.Def> defs = ConfigSchema.build(tab, config);
		int controlWidth = Math.min(190, Math.max(120, contentWidth() / 3));
		int labelWidth = contentWidth() - controlWidth - 28;
		int controlX = contentX() + contentWidth() - controlWidth - 10;
		int top = listTop();

		for (int i = 0; i < defs.size(); i++) {
			ConfigSchema.Def def = defs.get(i);
			int y = top + i * ROW_HEIGHT - scroll;
			if (y < listTop() - ROW_HEIGHT || y + 20 > listBottom()) continue;
			AbstractWidget widget = OptionControls.build(def, controlX, y, controlWidth, 20,
					changed -> {
						Debug4J.CONFIG.markDirty();
						if (changed.option().keybind()) Debug4J.applyKeys();
					},
					() -> openColorPicker(def));
			addRenderableWidget(widget);
			rows.add(new UiRow(def, widget, contentX() + 12, y, labelWidth, 20));
		}
		int visible = listBottom() - listTop();
		maxScroll = Math.max(0, defs.size() * ROW_HEIGHT - visible);
		if (scroll > maxScroll) scroll = maxScroll;
	}

	private void openColorPicker(ConfigSchema.Def def) {
		int current = (int) OptionControls.get(def);
		this.minecraft.gui.setScreen(new ColorPickerScreen(this, current, value -> {
			OptionControls.set(def, value);
			Debug4J.CONFIG.markDirty();
			rebuildWidgets();
		}));
	}

	private void buildProfiles() {
		Config config = Debug4J.CONFIG.get();
		int x = contentX() + 12;
		int y = listTop();
		EditBox name = new EditBox(this.font, x, y, Math.min(220, contentWidth() - 24), 20,
				Component.translatable("debug4j.profile.name"));
		name.setValue(profileNameValue);
		name.setHint(Component.translatable("debug4j.profile.name"));
		name.setResponder(value -> profileNameValue = value);
		addRenderableWidget(name);

		int buttonY = y + 26;
		int bw = 84;
		addRenderableWidget(Button.builder(Component.translatable("debug4j.profile.save"), b -> {
			String nameValue = profileNameValue.isBlank() ? "profile" : profileNameValue;
			if (Debug4J.CONFIG.saveProfile(nameValue)) {
				Debug4J.feedback(Component.translatable("debug4j.profile.saved", nameValue));
				rebuildWidgets();
			}
		}).bounds(x, buttonY, bw, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.profile.load"), b -> {
			if (Debug4J.CONFIG.loadProfile(profileNameValue)) {
				Debug4J.feedback(Component.translatable("debug4j.profile.loaded", profileNameValue));
				rebuildWidgets();
			}
		}).bounds(x + bw + 4, buttonY, bw, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.profile.delete"), b -> {
			if (Debug4J.CONFIG.deleteProfile(profileNameValue)) {
				Debug4J.feedback(Component.translatable("debug4j.profile.deleted", profileNameValue));
				rebuildWidgets();
			}
		}).bounds(x + (bw + 4) * 2, buttonY, bw, 20).build());

		int listY = buttonY + 30;
		List<String> profiles = Debug4J.CONFIG.listProfiles();
		for (int i = 0; i < profiles.size() && i < 6; i++) {
			String profile = profiles.get(i);
			int py = listY + i * 24;
			addRenderableWidget(Button.builder(Component.literal(profile), b -> {
				if (Debug4J.CONFIG.loadProfile(profile)) {
					profileNameValue = profile;
					Debug4J.feedback(Component.translatable("debug4j.profile.loaded", profile));
					rebuildWidgets();
				}
			}).bounds(x, py, 180, 20).build());
		}

		int presetX = x + 200;
		addRenderableWidget(Button.builder(Component.translatable("debug4j.profile.preset_dev"), b -> loadPreset("Dev"))
				.bounds(presetX, listY, 110, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.profile.preset_perf"), b -> loadPreset("Performance"))
				.bounds(presetX, listY + 24, 110, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.profile.preset_min"), b -> loadPreset("Minimal"))
				.bounds(presetX, listY + 48, 110, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.profile.reset_all"), b -> {
			Debug4J.CONFIG.set(new Config());
			rebuildWidgets();
		}).bounds(presetX, listY + 84, 110, 20).build());
	}

	private void loadPreset(String name) {
		if (Debug4J.CONFIG.loadProfile(name)) {
			profileNameValue = name;
			Debug4J.feedback(Component.translatable("debug4j.profile.loaded", name));
			rebuildWidgets();
		}
	}

	private void buildFooter() {
		int bottom = contentY() + contentHeight() - 26;
		int x = contentX() + 12;
		if (tab == Tab.CONSOLE) {
			addRenderableWidget(Button.builder(Component.translatable("debug4j.button.open_console"),
					b -> this.minecraft.gui.setScreen(new ConsoleScreen(this)))
					.bounds(x, bottom, 110, 20).build());
		} else if (tab == Tab.HUD) {
			addRenderableWidget(Button.builder(Component.translatable("debug4j.button.hud_editor"),
					b -> this.minecraft.gui.setScreen(new HudEditorScreen(this)))
					.bounds(x, bottom, 110, 20).build());
			addRenderableWidget(Button.builder(Component.translatable("debug4j.button.reset_layout"), b -> {
				Debug4J.HUD.resetLayout();
				Debug4J.CONFIG.markDirty();
				rebuildWidgets();
			}).bounds(x + 114, bottom, 110, 20).build());
		} else if (tab == Tab.NETWORK) {
			addRenderableWidget(Button.builder(Component.translatable("debug4j.button.packet_log"),
					b -> this.minecraft.gui.setScreen(new PacketLogScreen(this)))
					.bounds(x, bottom, 110, 20).build());
		} else if (tab == Tab.KEYS) {
			addRenderableWidget(Button.builder(Component.translatable("debug4j.button.reset_keys"), b -> {
				Debug4J.CONFIG.resetTab(Tab.KEYS);
				Debug4J.applyKeys();
				rebuildWidgets();
			}).bounds(x, bottom, 110, 20).build());
		}

		int right = contentX() + contentWidth() - 10;
		addRenderableWidget(Button.builder(Component.translatable("debug4j.button.reset_tab"), b -> {
			Debug4J.CONFIG.resetTab(tab);
			rebuildWidgets();
		}).bounds(right - 190, bottom, 90, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(right - 96, bottom, 96, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// The vanilla background (blurred world or menu dirt) is already drawn by
		// Screen#extractBackground; everything here stays neutral and vanilla.
		graphics.text(this.font, this.title, 12, 12, 0xFFFFFFFF, true);
		graphics.text(this.font, "v" + version(), 12, 24, 0xFFA0A0A0, false);

		int cx = contentX();
		int cy = contentY();
		int cw = contentWidth();

		String header = Component.translatable("debug4j.tab." + tab.key).getString();
		graphics.text(this.font, header, cx + 12, cy + 8, 0xFFFFFFFF, true);
		String profile = Debug4J.CONFIG.get().activeProfile;
		String profileText = Component.translatable("debug4j.profile.active", profile).getString();
		graphics.text(this.font, profileText, cx + cw - 12 - this.font.width(profileText),
				cy + 8, 0xFFA0A0A0, false);
		graphics.fill(cx + 8, cy + 22, cx + cw - 8, cy + 23, 0x40FFFFFF);

		for (UiRow row : rows) {
			String label = Component.translatable(row.def.labelKey()).getString();
			if (label.equals(row.def.labelKey())) label = row.def.humanName();
			String shown = TextUtil.truncateToWidth(this.font, label, row.labelWidth);
			graphics.text(this.font, shown, row.labelX, row.labelY + 6, 0xFFFFFFFF, false);
			if (mouseX >= row.labelX && mouseX <= row.labelX + row.labelWidth
					&& mouseY >= row.labelY && mouseY <= row.labelY + row.labelHeight) {
				String tooltip = Component.translatable(row.def.tooltipKey()).getString();
				if (!tooltip.equals(row.def.tooltipKey())) {
					graphics.setTooltipForNextFrame(this.font, Component.literal(tooltip), mouseX, mouseY);
				}
			}
		}

		if (maxScroll > 0) {
			int trackTop = listTop();
			int trackHeight = listBottom() - listTop();
			int barHeight = Math.max(20, trackHeight * trackHeight / (trackHeight + maxScroll));
			int barY = trackTop + (trackHeight - barHeight) * scroll / maxScroll;
			graphics.fill(cx + cw - 5, trackTop, cx + cw - 3, trackTop + trackHeight, 0x40FFFFFF);
			graphics.fill(cx + cw - 5, barY, cx + cw - 3, barY + barHeight, 0xC0FFFFFF);
		}

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private String version() {
		return Debug4J.CONFIG.get().general.enabled ? "1.0.0" : "1.0.0 (disabled)";
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (tab != Tab.PROFILES && maxScroll > 0
				&& mouseX >= contentX() && mouseX <= contentX() + contentWidth()
				&& mouseY >= listTop() && mouseY <= listBottom()) {
			scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(scrollY * 24)));
			rebuildWidgets();
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			for (UiRow row : rows) {
				boolean overWidget = row.widget.isMouseOver(event.x(), event.y());
				boolean overLabel = event.x() >= row.labelX && event.x() <= row.labelX + row.labelWidth
						&& event.y() >= row.labelY && event.y() <= row.labelY + row.labelHeight;
				if (overWidget || overLabel) {
					OptionControls.reset(row.def);
					rebuildWidgets();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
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

	private record UiRow(ConfigSchema.Def def, AbstractWidget widget, int labelX, int labelY,
			int labelWidth, int labelHeight) {
	}
}
