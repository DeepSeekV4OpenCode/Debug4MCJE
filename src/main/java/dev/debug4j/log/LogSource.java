package dev.debug4j.log;

/** Where a log line came from. */
public enum LogSource {
	CLIENT("client"),
	INTEGRATED_SERVER("server"),
	CHAT("chat");

	public final String key;

	LogSource(String key) {
		this.key = key;
	}
}
