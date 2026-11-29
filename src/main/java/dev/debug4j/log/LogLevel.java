package dev.debug4j.log;

/** Log levels as they appear in {@code logs/latest.log}. Colors follow the
 * vanilla chat palette (gray, white, yellow, red, dark red). */
public enum LogLevel {
	TRACE(0, 0xFFAAAAAA),
	DEBUG(1, 0xFFAAAAAA),
	INFO(2, 0xFFFFFFFF),
	WARN(3, 0xFFFFFF55),
	ERROR(4, 0xFFFF5555),
	FATAL(5, 0xFFAA0000);

	public final int severity;
	public final int color;

	LogLevel(int severity, int color) {
		this.severity = severity;
		this.color = color;
	}

	public static LogLevel parse(String value) {
		try {
			return valueOf(value.toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return INFO;
		}
	}

	public boolean atLeast(LogLevel other) {
		return severity >= other.severity;
	}
}
