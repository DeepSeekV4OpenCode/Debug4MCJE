package dev.debug4j.log;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Filter used by the console screen and the console HUD. */
public final class LogFilter {
	public EnumSet<LogLevel> levels = EnumSet.allOf(LogLevel.class);
	public String query = "";
	public String logger = "";
	public String thread = "";
	public boolean regex;
	public boolean caseSensitive;
	public boolean includeIntegratedServer = true;
	public LogSource source;

	private Pattern pattern;
	private String preparedQuery = "\u0000";
	private boolean preparedRegex;
	private boolean preparedCase;

	public LogFilter prepare() {
		String q = query == null ? "" : query;
		if (!q.equals(preparedQuery) || regex != preparedRegex || caseSensitive != preparedCase) {
			preparedQuery = q;
			preparedRegex = regex;
			preparedCase = caseSensitive;
			pattern = null;
			if (regex && !q.isBlank()) {
				try {
					pattern = Pattern.compile(q, caseSensitive ? 0 : Pattern.CASE_INSENSITIVE);
				} catch (PatternSyntaxException ignored) {
					// Keep the filter usable while the user is still typing.
				}
			}
		}
		return this;
	}

	public boolean test(LogEntry entry) {
		if (!levels.contains(entry.level())) return false;
		if (!includeIntegratedServer && entry.source() == LogSource.INTEGRATED_SERVER) return false;
		if (source != null && entry.source() != source) return false;
		if (!logger.isBlank() && !contains(entry.logger(), logger)) return false;
		if (!thread.isBlank() && !contains(entry.thread(), thread)) return false;
		if (query == null || query.isBlank()) return true;
		if (pattern != null) {
			return pattern.matcher(entry.message()).find()
					|| pattern.matcher(entry.logger()).find()
					|| pattern.matcher(entry.thread()).find();
		}
		return contains(entry.message(), query) || contains(entry.logger(), query) || contains(entry.thread(), query);
	}

	public List<LogEntry> select(List<LogEntry> input, int max) {
		prepare();
		List<LogEntry> out = new ArrayList<>();
		for (LogEntry entry : input) {
			if (test(entry)) out.add(entry);
		}
		if (max > 0 && out.size() > max) {
			return new ArrayList<>(out.subList(out.size() - max, out.size()));
		}
		return out;
	}

	private boolean contains(String value, String needle) {
		if (value == null) return false;
		if (caseSensitive) return value.contains(needle);
		return value.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
	}
}
