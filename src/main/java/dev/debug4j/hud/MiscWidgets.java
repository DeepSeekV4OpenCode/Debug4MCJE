package dev.debug4j.hud;

import dev.debug4j.Debug4J;
import dev.debug4j.util.ClientStats;
import dev.debug4j.util.TextUtil;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.Connection;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Sound, renderer, network and mod-list widgets. */
public final class MiscWidgets {
	private MiscWidgets() {
	}

	public static void addAll(List<HudWidget> out) {
		out.add(new SoundWidget());
		out.add(new ShaderWidget());
		out.add(new AtlasWidget());
		out.add(new PacketLogWidget());
		out.add(new ChannelWidget());
		out.add(new ConnectionWidget());
		out.add(new ModListWidget());
	}

	public static final class SoundWidget extends HudWidget {
		public SoundWidget() {
			super("sounds", "debug4j.widget.sounds");
		}

		@Override
		public List<String> lines() {
			String debug = client.getSoundManager().getChannelDebugString();
			List<String> lines = new ArrayList<>(2);
			lines.add("channels " + (debug == null || debug.isBlank() ? "idle" : TextUtil.truncate(debug.lines().findFirst().orElse("idle"), 70)));
			lines.add("sounds " + client.getSoundManager().getAvailableSounds().size() + " available");
			return lines;
		}
	}

	public static final class ShaderWidget extends HudWidget {
		public ShaderWidget() {
			super("shaders", "debug4j.widget.shaders");
		}

		@Override
		public List<String> lines() {
			long postEffects = client.getShaderManager().getAvailablePostEffects().count();
			List<String> lines = new ArrayList<>(2);
			lines.add("pipeline " + TextUtil.shortId(String.valueOf(client.getShaderManager().getName())));
			lines.add("post effects " + postEffects);
			return lines;
		}
	}

	public static final class AtlasWidget extends HudWidget {
		public AtlasWidget() {
			super("atlas", "debug4j.widget.atlas");
		}

		@Override
		public List<String> lines() {
			List<String> lines = new ArrayList<>(2);
			lines.add("blocks " + atlasSize(TextureAtlas.LOCATION_BLOCKS));
			lines.add("items " + atlasSize(TextureAtlas.LOCATION_ITEMS));
			return lines;
		}

		private String atlasSize(Identifier id) {
			var texture = client.getTextureManager().getTexture(id);
			if (texture == null || texture.getTexture() == null) return "n/a";
			return texture.getTexture().getWidth(0) + "x" + texture.getTexture().getHeight(0);
		}
	}

	public static final class PacketLogWidget extends HudWidget {
		public PacketLogWidget() {
			super("packet_log", "debug4j.widget.packet_log");
		}

		@Override
		public List<String> lines() {
			ClientStats stats = Debug4J.STATS;
			List<ClientStats.PacketRecord> records = stats.packetSnapshot();
			List<String> lines = new ArrayList<>(4);
			lines.add("packets " + records.size() + " buffered");
			int start = Math.max(0, records.size() - 4);
			for (int i = start; i < records.size(); i++) {
				ClientStats.PacketRecord record = records.get(i);
				lines.add((record.inbound() ? "← " : "→ ") + TextUtil.truncate(record.name(), 54));
			}
			return lines;
		}
	}

	public static final class ChannelWidget extends HudWidget {
		public ChannelWidget() {
			super("channels", "debug4j.widget.channels");
		}

		@Override
		public List<String> lines() {
			var channel = Debug4J.STATS.channel();
			if (channel == null) return List.of("pipeline n/a");
			List<String> names = channel.pipeline().names().stream().limit(8).collect(Collectors.toList());
			List<String> lines = new ArrayList<>(2);
			lines.add("pipeline " + names.size() + " handlers");
			lines.add(TextUtil.truncate(String.join(" > ", names), 80));
			return lines;
		}
	}

	public static final class ConnectionWidget extends HudWidget {
		public ConnectionWidget() {
			super("connection", "debug4j.widget.connection");
		}

		@Override
		public List<String> lines() {
			Connection connection = Debug4J.STATS.connection();
			List<String> lines = new ArrayList<>(2);
			if (connection == null) {
				lines.add("connection none");
			} else {
				lines.add(TextUtil.truncate(Debug4J.STATS.remoteAddress(), 60));
				lines.add((connection.isMemoryConnection() ? "integrated" : "network")
						+ "  " + connection.getReceiving().name().toLowerCase(Locale.ROOT)
						+ " / " + connection.getSending().name().toLowerCase(Locale.ROOT));
			}
			return lines;
		}
	}

	public static final class ModListWidget extends HudWidget {
		private long cachedAt;
		private List<String> cached = List.of();

		public ModListWidget() {
			super("mods", "debug4j.widget.mods");
		}

		@Override
		public List<String> lines() {
			long now = System.currentTimeMillis();
			if (now - cachedAt < 5000 && !cached.isEmpty()) return cached;
			List<ModContainer> mods = new ArrayList<>(FabricLoader.getInstance().getAllMods());
			mods.sort((a, b) -> a.getMetadata().getName().compareToIgnoreCase(b.getMetadata().getName()));
			List<String> lines = new ArrayList<>(3);
			lines.add("mods " + mods.size());
			String names = mods.stream().limit(6).map(m -> m.getMetadata().getName())
					.collect(Collectors.joining(", "));
			lines.add(TextUtil.truncate(names, 84));
			cached = lines;
			cachedAt = now;
			return cached;
		}
	}
}
