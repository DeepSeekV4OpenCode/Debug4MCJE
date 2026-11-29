package dev.debug4j.hud;

import dev.debug4j.Debug4J;
import dev.debug4j.config.Config;
import dev.debug4j.util.ClientStats;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Frame, server, network and resource widgets. */
public final class PerformanceWidgets {
	private PerformanceWidgets() {
	}

	public static void addAll(List<HudWidget> out) {
		out.add(new FpsWidget());
		out.add(new TickWidget());
		out.add(new PingWidget());
		out.add(new PacketRateWidget());
		out.add(new MemoryWidget());
		out.add(new CpuGpuWidget());
		out.add(new ThreadWidget());
		out.add(new RenderWidget());
		out.add(new ChunkWidget());
		out.add(new EntityWidget());
	}

	public static final class FpsWidget extends HudWidget {
		public FpsWidget() {
			super("fps", "debug4j.widget.fps");
		}

		@Override
		public List<String> lines() {
			ClientStats stats = Debug4J.STATS;
			List<String> lines = new ArrayList<>(3);
			lines.add("FPS " + client.getFps() + "  (avg " + TextUtil.fmt(stats.avgFps(), 1) + ")");
			lines.add("min " + TextUtil.fmt(stats.minFps(), 1) + "  1% low "
					+ TextUtil.fmt(stats.onePercentLow(), 1));
			lines.add("frame " + TextUtil.fmt(stats.frameTimeMs(), 2) + " ms");
			return lines;
		}

		@Override
		public int graphHeight() {
			Config config = Debug4J.CONFIG.get();
			return config.performance.showFpsGraph ? config.performance.graphHeight : 0;
		}

		@Override
		public void renderGraph(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
			List<Long> samples = Debug4J.STATS.frameNanos();
			if (samples.isEmpty() || width <= 0 || height <= 0) return;
			int count = Math.min(samples.size(), width);
			int start = samples.size() - count;
			long worst = 1;
			for (int i = start; i < samples.size(); i++) worst = Math.max(worst, samples.get(i));
			for (int i = 0; i < count; i++) {
				long value = samples.get(start + i);
				int bar = Math.max(1, (int) (value * height / (double) worst));
				int color = value > 33_000_000L ? 0xFFFF5555 : value > 20_000_000L ? 0xFFFFFF55 : 0xFF55FF55;
				graphics.fill(x + i, y + height - bar, x + i + 1, y + height, color);
			}
		}
	}

	public static final class TickWidget extends HudWidget {
		public TickWidget() {
			super("tick", "debug4j.widget.tick");
		}

		@Override
		public List<String> lines() {
			ClientStats stats = Debug4J.STATS;
			double mspt = stats.serverMspt(client);
			double tps = stats.serverTps(client);
			List<String> lines = new ArrayList<>(2);
			if (mspt < 0) {
				lines.add("TPS n/a (remote server)");
				lines.add("client tick " + TextUtil.fmt(1000.0 / Math.max(1, client.getFps()), 2) + " ms/frame");
			} else {
				lines.add("TPS " + TextUtil.fmt(tps, 2) + "  MSPT " + TextUtil.fmt(mspt, 2));
				lines.add("server ticks " + (client.getSingleplayerServer() == null ? 0
						: client.getSingleplayerServer().getTickCount()));
			}
			return lines;
		}
	}

	public static final class PingWidget extends HudWidget {
		public PingWidget() {
			super("ping", "debug4j.widget.ping");
		}

		@Override
		public List<String> lines() {
			List<String> lines = new ArrayList<>(2);
			ClientPacketListener listener = client.getConnection();
			if (listener == null || client.player == null) {
				lines.add("ping n/a");
			} else {
				PlayerInfo info = listener.getPlayerInfo(client.player.getUUID());
				lines.add("ping " + (info == null ? "n/a" : info.getLatency() + " ms"));
			}
			lines.add("server " + Debug4J.STATS.serverBrand(client));
			return lines;
		}
	}

	public static final class PacketRateWidget extends HudWidget {
		public PacketRateWidget() {
			super("packets", "debug4j.widget.packets");
		}

		@Override
		public List<String> lines() {
			ClientStats stats = Debug4J.STATS;
			List<String> lines = new ArrayList<>(2);
			lines.add("in  " + TextUtil.fmt(stats.packetsInPerSecond(), 1) + " pkt/s");
			lines.add("out " + TextUtil.fmt(stats.packetsOutPerSecond(), 1) + " pkt/s");
			return lines;
		}
	}

	public static final class MemoryWidget extends HudWidget {
		public MemoryWidget() {
			super("memory", "debug4j.widget.memory");
		}

		@Override
		public List<String> lines() {
			Runtime runtime = Runtime.getRuntime();
			long max = runtime.maxMemory();
			long used = runtime.totalMemory() - runtime.freeMemory();
			List<String> lines = new ArrayList<>(2);
			lines.add("heap " + TextUtil.bytes(used) + " / " + TextUtil.bytes(max));
			lines.add("used " + TextUtil.pct(max <= 0 ? 0 : used * 100.0 / max));
			return lines;
		}
	}

	public static final class CpuGpuWidget extends HudWidget {
		public CpuGpuWidget() {
			super("cpu_gpu", "debug4j.widget.cpu_gpu");
		}

		@Override
		public List<String> lines() {
			List<String> lines = new ArrayList<>(2);
			lines.add("cpu " + TextUtil.pct(cpuLoad()));
			lines.add("gpu " + TextUtil.pct(client.getGpuUtilization() * 100.0));
			return lines;
		}

		private double cpuLoad() {
			try {
				java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
				if (bean instanceof com.sun.management.OperatingSystemMXBean sun) {
					double load = sun.getCpuLoad();
					return load < 0 ? 0 : load * 100.0;
				}
			} catch (Throwable ignored) {
				// Not available on every JVM; keep the widget usable.
			}
			return 0;
		}
	}

	public static final class ThreadWidget extends HudWidget {
		public ThreadWidget() {
			super("threads", "debug4j.widget.threads");
		}

		@Override
		public List<String> lines() {
			ThreadMXBean bean = ManagementFactory.getThreadMXBean();
			List<String> lines = new ArrayList<>(2);
			lines.add("threads " + bean.getThreadCount());
			lines.add("peak " + bean.getPeakThreadCount() + "  daemon "
					+ bean.getDaemonThreadCount());
			return lines;
		}
	}

	public static final class RenderWidget extends HudWidget {
		public RenderWidget() {
			super("render", "debug4j.widget.render");
		}

		@Override
		public List<String> lines() {
			List<String> lines = new ArrayList<>(2);
			lines.add("render distance " + client.options.getEffectiveRenderDistance() + " chunks");
			lines.add("gui scale " + client.options.guiScale().get() + "  particles "
					+ client.options.particles().get().name().toLowerCase(Locale.ROOT));
			return lines;
		}
	}

	public static final class ChunkWidget extends HudWidget {
		public ChunkWidget() {
			super("chunks", "debug4j.widget.chunks");
		}

		@Override
		public List<String> lines() {
			List<String> lines = new ArrayList<>(2);
			lines.add("chunks " + Debug4J.STATS.loadedChunks(client));
			lines.add("particles " + client.particleEngine.countParticles());
			return lines;
		}
	}

	public static final class EntityWidget extends HudWidget {
		public EntityWidget() {
			super("entities", "debug4j.widget.entities");
		}

		@Override
		public List<String> lines() {
			List<String> lines = new ArrayList<>(2);
			lines.add("entities " + Debug4J.STATS.entityCount(client));
			lines.add("block entities " + Debug4J.STATS.blockEntityCount(client));
			return lines;
		}
	}
}
