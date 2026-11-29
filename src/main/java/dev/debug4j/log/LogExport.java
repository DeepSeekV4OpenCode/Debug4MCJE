package dev.debug4j.log;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Writes filtered log lines to a text file. */
public final class LogExport {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private LogExport() {
	}

	public static Path write(List<LogEntry> entries, Path directory) throws IOException {
		Files.createDirectories(directory);
		Path file = directory.resolve("debug4j-" + STAMP.format(LocalDateTime.now()) + ".log");
		try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			for (LogEntry entry : entries) {
				writer.write(entry.plain());
				writer.newLine();
			}
		}
		return file;
	}
}
