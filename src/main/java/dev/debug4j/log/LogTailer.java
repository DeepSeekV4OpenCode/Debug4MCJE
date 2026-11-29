package dev.debug4j.log;

import dev.debug4j.Debug4J;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tails {@code logs/latest.log} from a daemon thread. The integrated server
 * writes into the same file, so singleplayer server output is included without
 * touching server internals.
 */
public final class LogTailer {
	private static final Pattern FULL = Pattern.compile(
			"^\\[(\\d{2}):(\\d{2}):(\\d{2})\\] \\[([^/\\]]+)/([A-Z]+)\\] \\((.*?)\\) (.*)$");
	private static final Pattern SHORT = Pattern.compile(
			"^\\[(\\d{2}):(\\d{2}):(\\d{2})\\] \\[([^/\\]]+)/([A-Z]+)\\] (.*)$");
	private static final int MAX_MESSAGE = 8000;
	/** Safety cap for "full log" mode; real logs are far smaller. */
	private static final long FULL_MAX_BYTES = 128L * 1024 * 1024;

	private static volatile boolean started;
	private static volatile boolean running = true;
	private static volatile boolean reloadRequested;
	private static long position;
	private static String carry = "";
	private static LogEntry last;

	private LogTailer() {
	}

	public static void start() {
		if (started) return;
		started = true;
		Thread thread = new Thread(LogTailer::run, "Debug4J Log Tailer");
		thread.setDaemon(true);
		thread.start();
	}

	/** Asks the tailer to re-read the file, e.g. after toggling full-log mode. */
	public static void reload() {
		if (started) reloadRequested = true;
	}

	private static void run() {
		Path path = Minecraft.getInstance().gameDirectory.toPath().resolve("logs").resolve("latest.log");
		try {
			for (int i = 0; i < 40 && !Files.exists(path); i++) {
				Thread.sleep(250);
			}
			loadInitial(path);
			while (running) {
				Thread.sleep(250);
				if (reloadRequested) {
					reloadRequested = false;
					reload(path);
					continue;
				}
				poll(path);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Throwable t) {
			Debug4J.LOGGER.warn("Debug4J log tailer stopped", t);
		}
	}

	private static void reload(Path path) throws IOException {
		if (Debug4J.LOGS != null) Debug4J.LOGS.clear();
		last = null;
		carry = "";
		position = 0;
		loadInitial(path);
	}

	private static void loadInitial(Path path) throws IOException {
		if (!Files.exists(path) || Debug4J.LOGS == null) return;
		long size = Files.size(path);
		boolean full = Debug4J.CONFIG != null && Debug4J.CONFIG.get().console.fullLog;
		long from = full
				? Math.max(0, size - FULL_MAX_BYTES)
				: Math.max(0, size - 512 * 1024);
		byte[] bytes = read(path, from, size);
		position = size;
		String text = new String(bytes, StandardCharsets.UTF_8);
		String[] lines = text.split("\n", -1);
		int start = from > 0 ? 1 : 0;
		for (int i = start; i < lines.length; i++) {
			parseLine(lines[i], true);
		}
		carry = "";
	}

	private static void poll(Path path) throws IOException {
		if (!Files.exists(path) || Debug4J.LOGS == null) return;
		long size = Files.size(path);
		if (size < position) {
			position = 0;
			carry = "";
		}
		if (size == position) return;
		byte[] bytes = read(path, position, size);
		position = size;
		carry += new String(bytes, StandardCharsets.UTF_8);
		int index;
		while ((index = carry.indexOf('\n')) >= 0) {
			String line = carry.substring(0, index);
			carry = carry.substring(index + 1);
			parseLine(line, false);
		}
		if (carry.length() > 64 * 1024) {
			parseLine(carry, false);
			carry = "";
		}
	}

	private static byte[] read(Path path, long from, long to) throws IOException {
		int length = (int) Math.min(Integer.MAX_VALUE, to - from);
		ByteBuffer buffer = ByteBuffer.allocate(length);
		try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
			channel.position(from);
			while (buffer.hasRemaining()) {
				if (channel.read(buffer) < 0) break;
			}
		}
		return buffer.array();
	}

	private static void parseLine(String raw, boolean initial) {
		if (raw == null) return;
		String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
		if (line.isBlank()) return;

		Matcher matcher = FULL.matcher(line);
		String time = null;
		String thread;
		String levelName;
		String logger;
		String message;

		if (matcher.matches()) {
			time = matcher.group(1) + ":" + matcher.group(2) + ":" + matcher.group(3);
			thread = matcher.group(4);
			levelName = matcher.group(5);
			logger = matcher.group(6);
			message = matcher.group(7);
		} else {
			matcher = SHORT.matcher(line);
			if (matcher.matches()) {
				time = matcher.group(1) + ":" + matcher.group(2) + ":" + matcher.group(3);
				thread = matcher.group(4);
				levelName = matcher.group(5);
				logger = "unknown";
				message = matcher.group(6);
			} else {
				// Stack traces and wrapped lines belong to the previous entry.
				if (last != null && (line.startsWith("\t") || line.startsWith(" ")
						|| line.startsWith("Caused by") || line.startsWith("Suppressed")
						|| line.startsWith("... "))) {
					Debug4J.LOGS.add(new LogEntry(last.time(), last.level(), last.logger(), last.thread(),
							truncate(line), last.source()));
					return;
				}
				// Unknown format: keep the raw line instead of silently dropping it.
				last = new LogEntry(System.currentTimeMillis(), LogLevel.INFO, "raw", "-",
						truncate(line), LogSource.CLIENT);
				Debug4J.LOGS.add(last);
				return;
			}
		}

		long millis = timeMillis(time, initial);
		LogLevel level = LogLevel.parse(levelName);
		LogSource source = isServer(thread, logger) ? LogSource.INTEGRATED_SERVER : LogSource.CLIENT;
		last = new LogEntry(millis, level, logger, thread, truncate(message), source);
		Debug4J.LOGS.add(last);
	}

	private static boolean isServer(String thread, String logger) {
		return thread.contains("Server thread")
				|| thread.contains("Netty Server IO")
				|| thread.startsWith("Server")
				|| logger.startsWith("net.minecraft.server")
				|| logger.contains("MinecraftServer");
	}

	private static long timeMillis(String time, boolean initial) {
		try {
			LocalTime local = LocalTime.parse(time);
			LocalDate date = LocalDate.now();
			long millis = local.atDate(date).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
			if (millis > System.currentTimeMillis() + 3_600_000L) {
				millis -= 86_400_000L;
			}
			return millis;
		} catch (Exception e) {
			return System.currentTimeMillis();
		}
	}

	private static String truncate(String message) {
		if (message.length() <= MAX_MESSAGE) return message;
		return message.substring(0, MAX_MESSAGE) + "…";
	}
}
