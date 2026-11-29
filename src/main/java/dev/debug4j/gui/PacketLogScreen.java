package dev.debug4j.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.util.ClientStats;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Live packet log. Only packet class names and directions are recorded. */
public final class PacketLogScreen extends Screen {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
	private static final int TOP = 56;

	private final Screen parent;
	private EditBox search;
	private String searchText = "";
	private boolean paused;
	private int scroll;
	private int selected = -1;
	private List<ClientStats.PacketRecord> snapshot = List.of();
	private long lastRefresh;

	public PacketLogScreen(Screen parent) {
		super(Component.translatable("debug4j.packets.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int right = this.width - 6;
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(right - 60, 6, 60, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.console.config"),
						b -> this.minecraft.gui.setScreen(new Debug4JScreen(this)))
				.bounds(right - 124, 6, 60, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.packets.clear"),
						b -> Debug4J.STATS.clearPackets())
				.bounds(right - 180, 6, 52, 20).build());
		addRenderableWidget(Button.builder(Component.literal(paused ? "Resume" : "Pause"), b -> {
			paused = !paused;
			b.setMessage(Component.literal(paused ? "Resume" : "Pause"));
		}).bounds(right - 236, 6, 52, 20).build());

		search = new EditBox(this.font, 10, 30, 220, 18, Component.translatable("debug4j.packets.filter"));
		search.setValue(searchText);
		search.setHint(Component.translatable("debug4j.packets.filter"));
		search.setResponder(value -> searchText = value);
		addRenderableWidget(search);
	}

	@Override
	public void tick() {
		long now = System.currentTimeMillis();
		if (!paused && now - lastRefresh > 100) {
			snapshot = Debug4J.STATS.packetSnapshot();
			lastRefresh = now;
		}
	}

	private List<ClientStats.PacketRecord> visible() {
		if (searchText.isBlank()) return snapshot;
		String needle = searchText.toLowerCase(Locale.ROOT);
		List<ClientStats.PacketRecord> out = new ArrayList<>();
		for (ClientStats.PacketRecord record : snapshot) {
			if (record.name().toLowerCase(Locale.ROOT).contains(needle)) out.add(record);
		}
		return out;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		graphics.text(this.font, this.title, 10, 12, 0xFFFFFFFF, true);
		String address = Debug4J.STATS.remoteAddress();
		graphics.text(this.font, address, 10 + this.font.width(this.title) + 12, 12, 0xFFA0A0A0, false);

		List<ClientStats.PacketRecord> records = visible();
		int x = 10;
		int y = TOP;
		int w = this.width - 20;
		int h = this.height - TOP - 10;
		graphics.fill(x, y, x + w, y + h, 0x90000000);

		int lineHeight = Math.max(9, this.font.lineHeight);
		int rows = Math.max(1, (h - 8) / lineHeight);
		int end = Math.max(0, records.size() - scroll);
		int start = Math.max(0, end - rows);

		graphics.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
		for (int i = start; i < end; i++) {
			ClientStats.PacketRecord record = records.get(i);
			int ly = y + 4 + (i - start) * lineHeight;
			if (i == selected) graphics.fill(x + 2, ly - 1, x + w - 2, ly + lineHeight - 1, 0x40FFFFFF);
			String time = TIME.format(Instant.ofEpochMilli(record.time()).atZone(ZoneId.systemDefault()));
			String direction = record.inbound() ? "IN " : "OUT";
			int color = record.inbound() ? 0xFF55FF55 : 0xFF55FFFF;
			String line = time + "  " + direction + "  " + record.name();
			graphics.text(this.font, TextUtil.truncateToWidth(this.font, line, w - 12), x + 5, ly, color, false);
		}
		graphics.disableScissor();

		String count = Component.translatable("debug4j.packets.count", records.size()).getString();
		graphics.text(this.font, count, x, y - 12, 0xFFA0A0A0, false);
		graphics.text(this.font, Component.translatable("debug4j.packets.hint").getString(),
				x + 120, y - 12, 0xFFA0A0A0, false);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (mouseY >= TOP) {
			int rows = Math.max(1, (this.height - TOP - 18) / Math.max(9, this.font.lineHeight));
			int max = Math.max(0, visible().size() - rows);
			scroll = Math.max(0, Math.min(max, scroll + (int) Math.round(scrollY * 3)));
			if (scroll > 0) paused = true;
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.y() >= TOP) {
			int lineHeight = Math.max(9, this.font.lineHeight);
			int rows = Math.max(1, (this.height - TOP - 18) / lineHeight);
			List<ClientStats.PacketRecord> records = visible();
			int end = Math.max(0, records.size() - scroll);
			int start = Math.max(0, end - rows);
			int index = start + (int) ((event.y() - TOP - 4) / lineHeight);
			selected = index >= start && index < end ? index : -1;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isCopy()) {
			List<ClientStats.PacketRecord> records = visible();
			if (selected >= 0 && selected < records.size()) {
				ClientStats.PacketRecord record = records.get(selected);
				this.minecraft.keyboardHandler.setClipboard(record.name());
			}
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
