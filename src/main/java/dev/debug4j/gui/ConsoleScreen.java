package dev.debug4j.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.config.Config;
import dev.debug4j.log.LogEntry;
import dev.debug4j.log.LogExport;
import dev.debug4j.log.LogFilter;
import dev.debug4j.log.LogLevel;
import dev.debug4j.log.LogSource;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Full-screen log console with live filters, copy/export and an optional
 * client command line. The command line only sends what the player types,
 * exactly like the vanilla chat screen.
 *
 * <p>Layout is computed from the screen width, so the screen also works at the
 * large GUI scales that produce small logical resolutions.</p>
 */
public final class ConsoleScreen extends Screen {
	private static final int MARGIN = 10;
	private static final int HEADER_Y = 6;
	private static final int FILTER_Y = 30;
	private static final int SECOND_ROW_Y = 52;
	private static final int LEVEL_Y = 74;
	private static final int LOG_TOP = 98;
	private static final int FOOTER = 14;

	private final Screen parent;
	private final LogFilter filter = new LogFilter();
	private final Map<LogLevel, Button> levelButtons = new EnumMap<>(LogLevel.class);

	private EditBox search;
	private EditBox logger;
	private EditBox thread;
	private EditBox command;
	private Button pauseButton;
	private Button autoScrollButton;
	private Button allButton;
	private int headerLeft = Integer.MAX_VALUE;

	private String searchText = "";
	private String loggerText = "";
	private String threadText = "";
	private String commandText = "";
	private String status = "";
	private boolean paused;
	private int scroll;
	private int selected = -1;
	private List<LogEntry> filtered = List.of();
	private long cacheVersion = -1;
	private String cacheSignature = "";

	public ConsoleScreen(Screen parent) {
		super(Component.translatable("debug4j.console.title"));
		this.parent = parent;
		Config.Console console = Debug4J.CONFIG.get().console;
		this.filter.regex = console.regexSearch;
		this.filter.caseSensitive = console.caseSensitive;
	}

	@Override
	protected void init() {
		levelButtons.clear();
		buildHeader();
		buildFilters();
		buildCommandLine();
	}

	private int commandRowHeight() {
		return Debug4J.CONFIG.get().console.commandInput ? 26 : 0;
	}

	private int logHeight() {
		return this.height - LOG_TOP - FOOTER - commandRowHeight();
	}

	private void buildHeader() {
		// Right-aligned vanilla buttons. Widths follow the translated label so
		// nothing is clipped at high GUI scales.
		int x = this.width - 6;
		x = addHeaderButton(x, Component.translatable("gui.done"), b -> onClose());
		x = addHeaderButton(x, Component.translatable("debug4j.console.config"),
				b -> this.minecraft.gui.setScreen(new Debug4JScreen(this)));
		x = addHeaderButton(x, Component.translatable("debug4j.console.clear"), b -> {
			Debug4J.LOGS.clear();
			selected = -1;
			status = Component.translatable("debug4j.console.cleared").getString();
		});
		x = addHeaderButton(x, Component.translatable("debug4j.console.export"), b -> export());
		x = addHeaderButton(x, Component.translatable("debug4j.console.copy_all"), b -> copyAll());
		x = addHeaderButton(x, Component.translatable("debug4j.console.copy_line"), b -> copySelected());
		int pauseWidth = Math.max(40, this.font.width(pauseLabel()) + 16);
		pauseButton = addRenderableWidget(Button.builder(pauseLabel(), b -> {
			paused = !paused;
			b.setMessage(pauseLabel());
		}).bounds(x - pauseWidth, HEADER_Y, pauseWidth, 20).build());
		headerLeft = x - pauseWidth;
	}

	private int addHeaderButton(int right, Component label, Button.OnPress onPress) {
		int width = Math.max(40, this.font.width(label) + 16);
		int x = right - width;
		addRenderableWidget(Button.builder(label, onPress)
				.bounds(x, HEADER_Y, width, 20).build());
		return x - 2;
	}

	private Component pauseLabel() {
		return Component.translatable(paused ? "debug4j.console.resume" : "debug4j.console.pause");
	}

	private Component autoScrollLabel() {
		boolean on = Debug4J.CONFIG.get().console.autoScroll;
		return Component.literal((on ? "• " : "  ")
				+ Component.translatable("debug4j.console.autoscroll").getString());
	}

	private void buildFilters() {
		int regexWidth = 44;
		int caseWidth = 44;
		int sourceWidth = 96;
		int searchWidth = Math.max(80, this.width - MARGIN * 2 - regexWidth - caseWidth - sourceWidth - 12);
		search = new EditBox(this.font, MARGIN, FILTER_Y, searchWidth, 18,
				Component.translatable("debug4j.console.search"));
		search.setValue(searchText);
		search.setHint(Component.translatable("debug4j.console.search"));
		search.setResponder(value -> searchText = value);
		addRenderableWidget(search);

		int x = MARGIN + searchWidth + 4;
		addRenderableWidget(Button.builder(regexLabel(), b -> {
			filter.regex = !filter.regex;
			b.setMessage(regexLabel());
		}).bounds(x, FILTER_Y, regexWidth, 18).build());
		x += regexWidth + 4;
		addRenderableWidget(Button.builder(caseLabel(), b -> {
			filter.caseSensitive = !filter.caseSensitive;
			b.setMessage(caseLabel());
		}).bounds(x, FILTER_Y, caseWidth, 18).build());
		x += caseWidth + 4;
		addRenderableWidget(Button.builder(sourceLabel(), b -> {
			filter.source = nextSource(filter.source);
			b.setMessage(sourceLabel());
		}).bounds(x, FILTER_Y, sourceWidth, 18).build());

		int autoWidth = 84;
		int remaining = Math.max(160, this.width - MARGIN * 2 - autoWidth - 8);
		int boxWidth = remaining / 2;
		logger = new EditBox(this.font, MARGIN, SECOND_ROW_Y, boxWidth, 18,
				Component.translatable("debug4j.console.logger"));
		logger.setValue(loggerText);
		logger.setHint(Component.translatable("debug4j.console.logger"));
		logger.setResponder(value -> loggerText = value);
		addRenderableWidget(logger);

		thread = new EditBox(this.font, MARGIN + boxWidth + 4, SECOND_ROW_Y, boxWidth, 18,
				Component.translatable("debug4j.console.thread"));
		thread.setValue(threadText);
		thread.setHint(Component.translatable("debug4j.console.thread"));
		thread.setResponder(value -> threadText = value);
		addRenderableWidget(thread);

		autoScrollButton = addRenderableWidget(Button.builder(autoScrollLabel(), b -> {
			Config config = Debug4J.CONFIG.get();
			config.console.autoScroll = !config.console.autoScroll;
			Debug4J.CONFIG.markDirty();
			if (config.console.autoScroll) {
				paused = false;
				if (pauseButton != null) pauseButton.setMessage(pauseLabel());
			}
			b.setMessage(autoScrollLabel());
		}).bounds(this.width - MARGIN - autoWidth, SECOND_ROW_Y, autoWidth, 18).build());

		int columns = LogLevel.values().length + 1;
		int levelWidth = Math.max(34, (this.width - MARGIN * 2 - (columns - 1) * 3) / columns);
		int lx = MARGIN;
		allButton = addRenderableWidget(Button.builder(allLinesLabel(), b -> {
			Config.Console console = Debug4J.CONFIG.get().console;
			console.fullLog = !console.fullLog;
			Debug4J.CONFIG.apply();
			b.setMessage(allLinesLabel());
		}).bounds(lx, LEVEL_Y, levelWidth, 18).build());
		lx += levelWidth + 3;
		for (LogLevel level : LogLevel.values()) {
			Button button = Button.builder(levelLabel(level), b -> {
				toggleLevel(level);
				b.setMessage(levelLabel(level));
			}).bounds(lx, LEVEL_Y, levelWidth, 18).build();
			addRenderableWidget(button);
			levelButtons.put(level, button);
			lx += levelWidth + 3;
		}
	}

	private void buildCommandLine() {
		Config config = Debug4J.CONFIG.get();
		if (!config.console.commandInput) return;
		int y = this.height - 24;
		command = new EditBox(this.font, MARGIN, y, this.width - MARGIN * 2 - 70, 18,
				Component.translatable("debug4j.console.command"));
		command.setValue(commandText);
		command.setHint(Component.translatable("debug4j.console.command_hint"));
		command.setMaxLength(1000);
		command.setResponder(value -> commandText = value);
		addRenderableWidget(command);
		addRenderableWidget(Button.builder(Component.translatable("debug4j.console.send"), b -> sendCommand())
				.bounds(this.width - MARGIN - 64, y, 64, 18).build());
	}

	private Component regexLabel() {
		return Component.literal(".* " + Component.translatable(filter.regex ? "debug4j.console.on"
				: "debug4j.console.off").getString());
	}

	private Component caseLabel() {
		return Component.literal("Aa " + Component.translatable(filter.caseSensitive ? "debug4j.console.on"
				: "debug4j.console.off").getString());
	}

	private Component sourceLabel() {
		String value = filter.source == null ? Component.translatable("debug4j.console.all").getString()
				: filter.source.key;
		return Component.literal(Component.translatable("debug4j.console.source").getString() + ": " + value);
	}

	private LogSource nextSource(LogSource current) {
		if (current == null) return LogSource.CLIENT;
		if (current == LogSource.CLIENT) return LogSource.INTEGRATED_SERVER;
		if (current == LogSource.INTEGRATED_SERVER) return LogSource.CHAT;
		return null;
	}

	private Component allLinesLabel() {
		boolean on = Debug4J.CONFIG.get().console.fullLog;
		return Component.literal((on ? "• " : "  ")
				+ Component.translatable("debug4j.console.all_lines").getString());
	}

	private Component levelLabel(LogLevel level) {
		boolean enabled = levelEnabled(level);
		return Component.literal((enabled ? "• " : "  ") + level.name());
	}

	private boolean levelEnabled(LogLevel level) {
		Config.Console console = Debug4J.CONFIG.get().console;
		return switch (level) {
			case TRACE -> console.levelTrace;
			case DEBUG -> console.levelDebug;
			case INFO -> console.levelInfo;
			case WARN -> console.levelWarn;
			case ERROR -> console.levelError;
			case FATAL -> console.levelFatal;
		};
	}

	private void toggleLevel(LogLevel level) {
		Config.Console console = Debug4J.CONFIG.get().console;
		switch (level) {
			case TRACE -> console.levelTrace = !console.levelTrace;
			case DEBUG -> console.levelDebug = !console.levelDebug;
			case INFO -> console.levelInfo = !console.levelInfo;
			case WARN -> console.levelWarn = !console.levelWarn;
			case ERROR -> console.levelError = !console.levelError;
			case FATAL -> console.levelFatal = !console.levelFatal;
		}
		if (console.fullLog) {
			// Clicking a level means the user wants filtering again.
			console.fullLog = false;
			Debug4J.CONFIG.apply();
			if (allButton != null) allButton.setMessage(allLinesLabel());
		} else {
			Debug4J.CONFIG.markDirty();
		}
	}

	private void sendCommand() {
		if (command == null) return;
		String text = command.getValue().trim();
		if (text.isEmpty()) return;
		var connection = this.minecraft.getConnection();
		if (connection == null) {
			status = Component.translatable("debug4j.console.no_connection").getString();
			return;
		}
		if (text.startsWith("/")) {
			connection.sendCommand(text.substring(1));
		} else {
			connection.sendChat(text);
		}
		Debug4J.LOGS.add(new LogEntry(System.currentTimeMillis(), LogLevel.INFO, "client", "Client",
				"> " + text, LogSource.CHAT));
		command.setValue("");
		commandText = "";
		paused = false;
		scroll = 0;
		status = "";
	}

	private void copySelected() {
		if (selected < 0 || selected >= filtered.size()) {
			status = Component.translatable("debug4j.console.nothing_selected").getString();
			return;
		}
		copy(filtered.get(selected).plain());
		status = Component.translatable("debug4j.console.copied_line").getString();
	}

	private void copyAll() {
		StringBuilder out = new StringBuilder();
		for (LogEntry entry : filtered) out.append(entry.plain()).append('\n');
		copy(out.toString());
		status = Component.translatable("debug4j.console.copied_all", filtered.size()).getString();
	}

	private void copy(String text) {
		this.minecraft.keyboardHandler.setClipboard(text);
	}

	private void export() {
		try {
			Path dir = this.minecraft.gameDirectory.toPath().resolve(Debug4J.CONFIG.get().console.exportDirectory);
			Path file = LogExport.write(filtered, dir);
			status = Component.translatable("debug4j.console.exported", file.toString()).getString();
		} catch (IOException e) {
			status = Component.translatable("debug4j.console.export_failed", e.getMessage()).getString();
		}
	}

	@Override
	public void tick() {
		if (!paused && Debug4J.CONFIG.get().console.autoScroll) scroll = 0;
		if (selected >= filtered.size()) selected = filtered.size() - 1;
		if (autoScrollButton != null) autoScrollButton.setMessage(autoScrollLabel());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// Vanilla background is drawn by the framework; only the log area gets a
		// dark, chat-like backdrop so the text stays readable.
		String title = TextUtil.truncateToWidth(this.font, this.title.getString(),
				Math.max(0, headerLeft - MARGIN - 8));
		graphics.text(this.font, title, MARGIN, 12, 0xFFFFFFFF, true);

		List<LogEntry> entries = entries();
		int logX = MARGIN;
		int logY = LOG_TOP;
		int logW = this.width - MARGIN * 2;
		int logH = logHeight();
		graphics.fill(logX, logY, logX + logW, logY + logH, 0x90000000);

		int lineHeight = Math.max(9, this.font.lineHeight);
		int visible = Math.max(1, (logH - 6) / lineHeight);
		int end = Math.max(0, entries.size() - scroll);
		int start = Math.max(0, end - visible);

		graphics.enableScissor(logX + 2, logY + 2, logX + logW - 2, logY + logH - 2);
		for (int i = start; i < end; i++) {
			LogEntry entry = entries.get(i);
			int y = logY + 4 + (i - start) * lineHeight;
			if (i == selected) {
				graphics.fill(logX + 2, y - 1, logX + logW - 2, y + lineHeight - 1, 0x40FFFFFF);
			}
			String text = TextUtil.truncateToWidth(this.font, entry.format(Debug4J.CONFIG.get().console), logW - 12);
			int color = entry.level().color;
			if (entry.source() == LogSource.CHAT) color = 0xFFFFFFFF;
			graphics.text(this.font, text, logX + 5, y, color, false);
		}
		graphics.disableScissor();

		if (entries.isEmpty()) {
			graphics.centeredText(this.font, Component.translatable("debug4j.console.empty"),
					this.width / 2, logY + logH / 2, 0xFFA0A0A0);
		}

		if (entries.size() > visible) {
			int track = logH - 8;
			int bar = Math.max(16, track * visible / entries.size());
			int maxScroll = Math.max(1, entries.size() - visible);
			int barY = logY + 4 + (track - bar) * Math.min(scroll, maxScroll) / maxScroll;
			graphics.fill(logX + logW - 5, logY + 4, logX + logW - 3, logY + 4 + track, 0x40FFFFFF);
			graphics.fill(logX + logW - 5, barY, logX + logW - 3, barY + bar, 0xC0FFFFFF);
		}

		String count = Component.translatable("debug4j.console.count", entries.size(),
				Debug4J.LOGS.size()).getString();
		if (Debug4J.CONFIG.get().console.fullLog) {
			count += "  •  " + Component.translatable("debug4j.console.full_log_hint").getString();
		}
		graphics.text(this.font, count, logX + 2, logY + logH + 3, 0xFFA0A0A0, false);
		if (!status.isBlank()) {
			graphics.text(this.font, TextUtil.truncate(status, 120), logX + 2 + this.font.width(count) + 16,
					logY + logH + 3, 0xFF55FF55, false);
		}

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private List<LogEntry> entries() {
		Config config = Debug4J.CONFIG.get();
		Config.Console console = config.console;
		EnumMap<LogLevel, Boolean> levels = new EnumMap<>(LogLevel.class);
		levels.put(LogLevel.TRACE, console.levelTrace);
		levels.put(LogLevel.DEBUG, console.levelDebug);
		levels.put(LogLevel.INFO, console.levelInfo);
		levels.put(LogLevel.WARN, console.levelWarn);
		levels.put(LogLevel.ERROR, console.levelError);
		levels.put(LogLevel.FATAL, console.levelFatal);

		String signature = levels + "|" + searchText + "|" + loggerText + "|" + threadText + "|"
				+ filter.regex + "|" + filter.caseSensitive + "|" + filter.source + "|"
				+ console.integratedServer + "|" + console.fullLog;
		long version = Debug4J.LOGS.version();
		if (version == cacheVersion && signature.equals(cacheSignature)) return filtered;

		if (console.fullLog) {
			// Full-log mode: no level, text, logger, thread or source filtering.
			filtered = Debug4J.LOGS.snapshot();
			cacheVersion = version;
			cacheSignature = signature;
			return filtered;
		}

		filter.levels.clear();
		for (Map.Entry<LogLevel, Boolean> entry : levels.entrySet()) {
			if (entry.getValue()) filter.levels.add(entry.getKey());
		}
		filter.query = searchText;
		filter.logger = loggerText;
		filter.thread = threadText;
		filter.includeIntegratedServer = console.integratedServer;
		filter.prepare();
		filtered = filter.select(Debug4J.LOGS.snapshot(), 6000);
		cacheVersion = version;
		cacheSignature = signature;
		return filtered;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int logH = logHeight();
		if (mouseX >= MARGIN && mouseX <= this.width - MARGIN
				&& mouseY >= LOG_TOP && mouseY <= LOG_TOP + logH) {
			int visible = Math.max(1, (logH - 6) / Math.max(9, this.font.lineHeight));
			int maxScroll = Math.max(0, filtered.size() - visible);
			scroll = Math.max(0, Math.min(maxScroll, scroll + (int) Math.round(scrollY * 3)));
			if (scroll > 0) {
				paused = true;
				if (pauseButton != null) pauseButton.setMessage(pauseLabel());
			}
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int logH = logHeight();
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.x() >= MARGIN && event.x() <= this.width - MARGIN
				&& event.y() >= LOG_TOP && event.y() <= LOG_TOP + logH) {
			int lineHeight = Math.max(9, this.font.lineHeight);
			int visible = Math.max(1, (logH - 6) / lineHeight);
			int end = Math.max(0, filtered.size() - scroll);
			int start = Math.max(0, end - visible);
			int index = start + (int) ((event.y() - LOG_TOP - 4) / lineHeight);
			selected = index >= start && index < end ? index : -1;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (command != null && command.isFocused() && event.isConfirmation()) {
			sendCommand();
			return true;
		}
		if (event.isCopy()) {
			copySelected();
			return true;
		}
		return super.keyPressed(event);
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
