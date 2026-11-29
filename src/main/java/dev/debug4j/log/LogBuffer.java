package dev.debug4j.log;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Thread-safe bounded log buffer. A version counter lets the UI cache filtered
 * snapshots and only rebuild them when new lines arrive.
 */
public final class LogBuffer {
	private final ArrayDeque<LogEntry> entries = new ArrayDeque<>();
	private int capacity;
	private long version;
	private long lastWarningTime;

	public LogBuffer(int capacity) {
		this.capacity = Math.max(100, capacity);
	}

	public synchronized void setCapacity(int capacity) {
		this.capacity = Math.max(100, capacity);
		while (entries.size() > this.capacity) {
			entries.removeFirst();
		}
		version++;
	}

	public synchronized void add(LogEntry entry) {
		entries.addLast(entry);
		while (entries.size() > capacity) {
			entries.removeFirst();
		}
		if (entry.level().severity >= LogLevel.WARN.severity) {
			lastWarningTime = System.currentTimeMillis();
		}
		version++;
	}

	public synchronized void addChat(String message) {
		add(new LogEntry(System.currentTimeMillis(), LogLevel.INFO, "chat", "Chat", message, LogSource.CHAT));
	}

	public synchronized void clear() {
		entries.clear();
		version++;
	}

	public synchronized List<LogEntry> snapshot() {
		return new ArrayList<>(entries);
	}

	public synchronized long version() {
		return version;
	}

	public synchronized long lastWarningTime() {
		return lastWarningTime;
	}

	public synchronized int size() {
		return entries.size();
	}
}
