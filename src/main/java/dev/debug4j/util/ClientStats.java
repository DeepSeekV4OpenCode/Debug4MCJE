package dev.debug4j.util;

import dev.debug4j.Debug4J;
import dev.debug4j.log.LogBuffer;
import io.netty.channel.Channel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;

import java.net.SocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Per-frame and per-connection statistics. Everything here is measured from
 * information the vanilla client already receives.
 */
public final class ClientStats {
	public record PacketRecord(long time, boolean inbound, String name) {
	}

	private static final ClientStats INSTANCE = new ClientStats();

	private final Deque<Long> frameNanos = new ArrayDeque<>();
	private final Deque<PacketRecord> packets = new ArrayDeque<>();
	private long lastFrameSample;
	private long lastPacketTime;
	private int history = 240;
	private int packetLimit = 500;
	private double avgFps;
	private double minFps;
	private double onePercentLow;
	private volatile Connection connection;
	private volatile Channel channel;
	private volatile String remoteAddress = "n/a";

	private ClientStats() {
	}

	public static ClientStats get() {
		return INSTANCE;
	}

	public void setHistorySize(int size) {
		history = Math.max(30, size);
	}

	public void sampleFrame(Minecraft client) {
		long now = System.nanoTime();
		if (lastFrameSample != 0) {
			long delta = now - lastFrameSample;
			if (delta > 0 && delta < 2_000_000_000L) {
				frameNanos.addLast(delta);
				while (frameNanos.size() > history) frameNanos.removeFirst();
			}
		}
		lastFrameSample = now;
		recompute();
	}

	private void recompute() {
		if (frameNanos.isEmpty()) return;
		long sum = 0;
		long max = 0;
		List<Long> values = new ArrayList<>(frameNanos);
		for (long value : values) {
			sum += value;
			max = Math.max(max, value);
		}
		double avgMs = (sum / (double) values.size()) / 1_000_000.0;
		avgFps = avgMs <= 0 ? 0 : 1000.0 / avgMs;
		minFps = max <= 0 ? 0 : 1_000_000_000.0 / max;

		values.sort((a, b) -> Long.compare(b, a));
		int slow = Math.max(1, values.size() / 100);
		long slowSum = 0;
		for (int i = 0; i < slow; i++) slowSum += values.get(i);
		double slowAvgMs = (slowSum / (double) slow) / 1_000_000.0;
		onePercentLow = slowAvgMs <= 0 ? 0 : 1000.0 / slowAvgMs;
	}

	public double avgFps() {
		return avgFps;
	}

	public double minFps() {
		return minFps;
	}

	public double onePercentLow() {
		return onePercentLow;
	}

	public double frameTimeMs() {
		return frameNanos.isEmpty() ? 0 : frameNanos.peekLast() / 1_000_000.0;
	}

	public List<Long> frameNanos() {
		return new ArrayList<>(frameNanos);
	}

	public void onPacket(boolean inbound, Packet<?> packet) {
		lastPacketTime = System.currentTimeMillis();
		if (Debug4J.CONFIG == null) return;
		if (!Debug4J.CONFIG.get().network.packetLog) return;
		if (inbound && !Debug4J.CONFIG.get().network.logIncoming) return;
		if (!inbound && !Debug4J.CONFIG.get().network.logOutgoing) return;
		PacketRecord record = new PacketRecord(lastPacketTime, inbound, packet.getClass().getSimpleName());
		synchronized (packets) {
			packets.addLast(record);
			while (packets.size() > packetLimit) packets.removeFirst();
		}
	}

	public List<PacketRecord> packetSnapshot() {
		synchronized (packets) {
			return new ArrayList<>(packets);
		}
	}

	public void clearPackets() {
		synchronized (packets) {
			packets.clear();
		}
	}

	public void setPacketLimit(int limit) {
		packetLimit = Math.max(10, limit);
		synchronized (packets) {
			while (packets.size() > packetLimit) packets.removeFirst();
		}
	}

	public long lastPacketTime() {
		return lastPacketTime;
	}

	public void setConnection(Connection connection, Channel channel) {
		this.connection = connection;
		this.channel = channel;
		SocketAddress address = connection.getRemoteAddress();
		this.remoteAddress = address == null ? "n/a" : address.toString();
	}

	public void clearConnection() {
		connection = null;
		channel = null;
		remoteAddress = "n/a";
	}

	public Connection connection() {
		return connection;
	}

	public Channel channel() {
		return channel;
	}

	public String remoteAddress() {
		return remoteAddress;
	}

	public float packetsInPerSecond() {
		Connection c = connection;
		return c == null ? 0 : c.getAverageReceivedPackets();
	}

	public float packetsOutPerSecond() {
		Connection c = connection;
		return c == null ? 0 : c.getAverageSentPackets();
	}

	public String serverBrand(Minecraft client) {
		ClientPacketListener listener = client.getConnection();
		if (listener == null) return "n/a";
		String brand = listener.serverBrand();
		return brand == null || brand.isBlank() ? "vanilla/unknown" : brand;
	}

	public double serverMspt(Minecraft client) {
		if (client.getSingleplayerServer() == null) return -1;
		long nanos = client.getSingleplayerServer().getAverageTickTimeNanos();
		return nanos / 1_000_000.0;
	}

	public double serverTps(Minecraft client) {
		double mspt = serverMspt(client);
		if (mspt <= 0) return -1;
		return Math.min(20.0, 1000.0 / mspt);
	}

	public int loadedChunks(Minecraft client) {
		if (client.level == null) return 0;
		return client.level.getChunkSource().getLoadedChunksCount();
	}

	public int entityCount(Minecraft client) {
		return client.level == null ? 0 : client.level.getEntityCount();
	}

	public int blockEntityCount(Minecraft client) {
		return client.level == null ? 0 : client.level.getGloballyRenderedBlockEntities().size();
	}

	public long lastWarningTime() {
		LogBuffer logs = Debug4J.LOGS;
		return logs == null ? 0 : logs.lastWarningTime();
	}
}
