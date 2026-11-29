package dev.debug4j.log;

import dev.debug4j.config.Config;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Immutable log line. */
public record LogEntry(long time, LogLevel level, String logger, String thread, String message, LogSource source) {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

	public String timeString() {
		return TIME.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));
	}

	public String plain() {
		return "[" + timeString() + "] [" + thread + "/" + level + "] (" + logger + ") " + message;
	}

	/** Formats a line for the console using the user's column settings. */
	public String format(Config.Console cfg) {
		StringBuilder out = new StringBuilder(96);
		if (cfg.showTimestamps) {
			out.append('[').append(timeString()).append("] ");
		}
		if (cfg.showLevel) {
			out.append('[').append(level).append("] ");
		}
		if (cfg.showSource) {
			out.append('[').append(source.key).append("] ");
		}
		if (cfg.showThread) {
			out.append('[').append(thread).append("] ");
		}
		if (cfg.showLogger) {
			out.append('(').append(logger).append(") ");
		}
		out.append(message);
		if (out.length() > cfg.maxLineLength) {
			out.setLength(Math.max(0, cfg.maxLineLength - 1));
			out.append('…');
		}
		return out.toString();
	}
}
