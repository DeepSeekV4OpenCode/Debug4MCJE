package dev.debug4j.config;

/**
 * Tabs of the options screen. The enum name is also used as a translation key
 * suffix ({@code debug4j.tab.<key>}).
 */
public enum Tab {
	GENERAL("general"),
	CONSOLE("console"),
	HUD("hud"),
	OVERLAYS("overlays"),
	NETWORK("network"),
	PERFORMANCE("performance"),
	KEYS("keys"),
	PROFILES("profiles");

	public final String key;

	Tab(String key) {
		this.key = key;
	}
}
