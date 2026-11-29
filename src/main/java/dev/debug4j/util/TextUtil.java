package dev.debug4j.util;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Small text and formatting helpers shared by the HUD and screens. */
public final class TextUtil {
	private TextUtil() {
	}

	public static String humanize(String camel) {
		StringBuilder out = new StringBuilder(camel.length() + 8);
		for (int i = 0; i < camel.length(); i++) {
			char c = camel.charAt(i);
			if (i > 0 && Character.isUpperCase(c)) out.append(' ');
			out.append(i == 0 ? Character.toUpperCase(c) : c);
		}
		return out.toString();
	}

	public static String keyName(int code) {
		if (code < 0) return "Unbound";
		try {
			return InputConstants.Type.KEYBOARD.getOrCreate(code).getDisplayName().getString();
		} catch (RuntimeException e) {
			return "Key " + code;
		}
	}

	public static String label(String key, String fallback) {
		String value = Component.translatable(key).getString();
		return value.equals(key) ? humanize(fallback) : value;
	}

	public static String fmt(double value, int decimals) {
		return String.format(Locale.ROOT, "%." + decimals + "f", value);
	}

	public static String pct(double value) {
		return fmt(value, 0) + "%";
	}

	public static String truncate(String text, int max) {
		if (text == null) return "";
		if (text.length() <= max) return text;
		return text.substring(0, Math.max(0, max - 1)) + "…";
	}

	public static String truncateToWidth(Font font, String text, int width) {
		if (text == null) return "";
		if (font.width(text) <= width) return text;
		String ellipsis = "…";
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end) + ellipsis) > width) {
			end--;
		}
		return text.substring(0, end) + ellipsis;
	}

	public static String shortId(Object id) {
		String value = String.valueOf(id);
		int colon = value.indexOf(':');
		return colon >= 0 ? value.substring(colon + 1) : value;
	}

	public static String hex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	public static int withAlpha(int rgb, int alpha) {
		return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
	}

	public static String clock(long ticks) {
		long day = Math.floorMod(ticks, 24000L);
		long hours = (day / 1000L + 6L) % 24L;
		long minutes = (day % 1000L) * 60L / 1000L;
		return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
	}

	public static String bytes(long value) {
		if (value < 1024) return value + " B";
		if (value < 1024 * 1024) return fmt(value / 1024.0, 1) + " KiB";
		if (value < 1024L * 1024 * 1024) return fmt(value / (1024.0 * 1024), 1) + " MiB";
		return fmt(value / (1024.0 * 1024 * 1024), 2) + " GiB";
	}
}
