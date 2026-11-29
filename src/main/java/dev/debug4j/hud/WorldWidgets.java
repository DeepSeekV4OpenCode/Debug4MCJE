package dev.debug4j.hud;

import dev.debug4j.Debug4J;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Position, world, target and inventory widgets. */
public final class WorldWidgets {
	private WorldWidgets() {
	}

	public static void addAll(List<HudWidget> out) {
		out.add(new PositionWidget());
		out.add(new RotationWidget());
		out.add(new VelocityWidget());
		out.add(new BiomeWidget());
		out.add(new LightWidget());
		out.add(new DimensionWidget());
		out.add(new TimeWidget());
		out.add(new WeatherWidget());
		out.add(new DifficultyWidget());
		out.add(new TargetBlockWidget());
		out.add(new TargetEntityWidget());
		out.add(new HeldItemWidget());
		out.add(new PlayerStatusWidget());
	}

	public static final class PositionWidget extends HudWidget {
		public PositionWidget() {
			super("position", "debug4j.widget.position");
		}

		@Override
		public List<String> lines() {
			if (client.player == null) return List.of();
			Vec3 pos = client.player.position();
			BlockPos block = client.player.blockPosition();
			List<String> lines = new ArrayList<>(3);
			lines.add("xyz " + TextUtil.fmt(pos.x, 2) + " / " + TextUtil.fmt(pos.y, 2) + " / " + TextUtil.fmt(pos.z, 2));
			lines.add("block " + block.getX() + " " + block.getY() + " " + block.getZ());
			lines.add("chunk " + (block.getX() >> 4) + " " + (block.getZ() >> 4)
					+ "  region " + (block.getX() >> 9) + " " + (block.getZ() >> 9));
			return lines;
		}
	}

	public static final class RotationWidget extends HudWidget {
		public RotationWidget() {
			super("rotation", "debug4j.widget.rotation");
		}

		@Override
		public List<String> lines() {
			if (client.player == null) return List.of();
			Direction facing = client.player.getDirection();
			List<String> lines = new ArrayList<>(2);
			lines.add("yaw " + TextUtil.fmt(client.player.getYRot(), 1)
					+ "  pitch " + TextUtil.fmt(client.player.getXRot(), 1));
			lines.add("facing " + facing.getName() + " (" + axis(facing) + ")");
			return lines;
		}

		private String axis(Direction direction) {
			return switch (direction.getAxis()) {
				case X -> direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? "+X" : "-X";
				case Y -> direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? "+Y" : "-Y";
				case Z -> direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? "+Z" : "-Z";
			};
		}
	}

	public static final class VelocityWidget extends HudWidget {
		public VelocityWidget() {
			super("velocity", "debug4j.widget.velocity");
		}

		@Override
		public List<String> lines() {
			if (client.player == null) return List.of();
			Vec3 motion = client.player.getDeltaMovement();
			double speed = motion.horizontalDistance() * 20.0;
			List<String> lines = new ArrayList<>(2);
			lines.add("motion " + TextUtil.fmt(motion.x, 3) + " / " + TextUtil.fmt(motion.y, 3)
					+ " / " + TextUtil.fmt(motion.z, 3));
			lines.add("speed " + TextUtil.fmt(speed, 2) + " b/s  "
					+ (client.player.onGround() ? "grounded" : "airborne"));
			return lines;
		}
	}

	public static final class BiomeWidget extends HudWidget {
		public BiomeWidget() {
			super("biome", "debug4j.widget.biome");
		}

		@Override
		public List<String> lines() {
			if (client.level == null || client.player == null) return List.of();
			String biome = client.level.getBiome(client.player.blockPosition()).getRegisteredName();
			return List.of("biome " + TextUtil.shortId(biome));
		}
	}

	public static final class LightWidget extends HudWidget {
		public LightWidget() {
			super("light", "debug4j.widget.light");
		}

		@Override
		public List<String> lines() {
			if (client.level == null || client.player == null) return List.of();
			BlockPos pos = client.player.blockPosition();
			int block = client.level.getLightEngine().getLayerListener(LightLayer.BLOCK).getLightValue(pos);
			int sky = client.level.getLightEngine().getLayerListener(LightLayer.SKY).getLightValue(pos);
			int raw = client.level.getLightEngine().getRawBrightness(pos, 0);
			List<String> lines = new ArrayList<>(2);
			lines.add("light block " + block + "  sky " + sky);
			lines.add("combined " + raw);
			return lines;
		}
	}

	public static final class DimensionWidget extends HudWidget {
		public DimensionWidget() {
			super("dimension", "debug4j.widget.dimension");
		}

		@Override
		public List<String> lines() {
			if (client.level == null) return List.of();
			String dimension = client.level.dimension().identifier().toString();
			return List.of("dimension " + TextUtil.shortId(dimension),
					"y range " + client.level.getMinY() + " .. " + (client.level.getMinY() + client.level.getHeight() - 1));
		}
	}

	public static final class TimeWidget extends HudWidget {
		public TimeWidget() {
			super("time", "debug4j.widget.time");
		}

		@Override
		public List<String> lines() {
			if (client.level == null) return List.of();
			long ticks = client.level.getOverworldClockTime();
			List<String> lines = new ArrayList<>(2);
			lines.add("time " + TextUtil.clock(ticks) + "  tick " + Math.floorMod(ticks, 24000L));
			lines.add("game time " + client.level.getLevelData().getGameTime());
			return lines;
		}
	}

	public static final class WeatherWidget extends HudWidget {
		public WeatherWidget() {
			super("weather", "debug4j.widget.weather");
		}

		@Override
		public List<String> lines() {
			if (client.level == null) return List.of();
			String weather = client.level.isThundering() ? "thunder" : client.level.isRaining() ? "rain" : "clear";
			List<String> lines = new ArrayList<>(2);
			lines.add("weather " + weather);
			lines.add("rain " + TextUtil.fmt(client.level.getRainLevel(1.0f) * 100, 0)
					+ "%  thunder " + TextUtil.fmt(client.level.getThunderLevel(1.0f) * 100, 0) + "%");
			return lines;
		}
	}

	public static final class DifficultyWidget extends HudWidget {
		public DifficultyWidget() {
			super("difficulty", "debug4j.widget.difficulty");
		}

		@Override
		public List<String> lines() {
			if (client.level == null) return List.of();
			var data = client.level.getLevelData();
			List<String> lines = new ArrayList<>(2);
			lines.add("difficulty " + data.getDifficulty().name().toLowerCase(Locale.ROOT)
					+ (data.isDifficultyLocked() ? " (locked)" : ""));
			lines.add(data.isHardcore() ? "hardcore" : "mode " + (client.isLocalServer() ? "singleplayer" : "multiplayer"));
			return lines;
		}
	}

	public static final class TargetBlockWidget extends HudWidget {
		public TargetBlockWidget() {
			super("target_block", "debug4j.widget.target_block");
		}

		@Override
		public List<String> lines() {
			if (client.level == null || !(client.hitResult instanceof BlockHitResult hit)
					|| hit.getType() != HitResult.Type.BLOCK) {
				return List.of("target none");
			}
			BlockPos pos = hit.getBlockPos();
			BlockState state = client.level.getBlockState(pos);
			List<String> lines = new ArrayList<>(4);
			lines.add(TextUtil.shortId(state.getBlock().getName().getString()) + " @ "
					+ pos.getX() + " " + pos.getY() + " " + pos.getZ());
			lines.add("face " + hit.getDirection().getName());
			String properties = properties(state);
			if (!properties.isEmpty()) lines.add(properties);
			lines.add("hardness " + TextUtil.fmt(state.getDestroySpeed(client.level, pos), 1)
					+ "  light " + state.getLightEmission());
			return lines;
		}

		private String properties(BlockState state) {
			if (state.getProperties().isEmpty()) return "";
			StringBuilder out = new StringBuilder();
			for (Property<?> property : state.getProperties()) {
				if (!out.isEmpty()) out.append(", ");
				out.append(property.getName()).append('=').append(value(state, property));
			}
			return TextUtil.truncate(out.toString(), 90);
		}

		@SuppressWarnings({"rawtypes", "unchecked"})
		private String value(BlockState state, Property property) {
			Object value = state.getValue(property);
			return property.getName((Comparable) value);
		}
	}

	public static final class TargetEntityWidget extends HudWidget {
		public TargetEntityWidget() {
			super("target_entity", "debug4j.widget.target_entity");
		}

		@Override
		public List<String> lines() {
			Entity entity = null;
			if (client.hitResult instanceof EntityHitResult hit) {
				entity = hit.getEntity();
			} else if (client.crosshairPickEntity != null) {
				entity = client.crosshairPickEntity;
			}
			if (entity == null) return List.of("entity none");
			List<String> lines = new ArrayList<>(3);
			lines.add(entity.getType().toShortString() + "  " + TextUtil.shortId(entity.getUUID().toString()));
			lines.add("name " + TextUtil.truncate(entity.getName().getString(), 42));
			if (entity instanceof LivingEntity living) {
				lines.add("health " + TextUtil.fmt(living.getHealth(), 1) + " / "
						+ TextUtil.fmt(living.getMaxHealth(), 1));
			} else {
				lines.add("pos " + TextUtil.fmt(entity.getX(), 1) + " " + TextUtil.fmt(entity.getY(), 1)
						+ " " + TextUtil.fmt(entity.getZ(), 1));
			}
			return lines;
		}
	}

	public static final class HeldItemWidget extends HudWidget {
		public HeldItemWidget() {
			super("held_item", "debug4j.widget.held_item");
		}

		@Override
		public List<String> lines() {
			if (client.player == null) return List.of();
			ItemStack stack = client.player.getInventory().getSelectedItem();
			if (stack.isEmpty()) return List.of("held empty");
			List<String> lines = new ArrayList<>(2);
			lines.add(TextUtil.truncate(stack.getHoverName().getString(), 42) + " x" + stack.getCount());
			lines.add(TextUtil.shortId(stack.getItem().toString())
					+ (stack.isDamageableItem() ? "  durability " + (stack.getMaxDamage() - stack.getDamageValue())
					+ "/" + stack.getMaxDamage() : ""));
			return lines;
		}
	}

	public static final class PlayerStatusWidget extends HudWidget {
		public PlayerStatusWidget() {
			super("player", "debug4j.widget.player");
		}

		@Override
		public List<String> lines() {
			if (client.player == null) return List.of();
			List<String> lines = new ArrayList<>(3);
			lines.add("health " + TextUtil.fmt(client.player.getHealth(), 1) + "/"
					+ TextUtil.fmt(client.player.getMaxHealth(), 1)
					+ "  food " + client.player.getFoodData().getFoodLevel());
			lines.add("armor " + client.player.getArmorValue() + "  xp " + client.player.experienceLevel
					+ "  score " + client.player.getScore());
			lines.add("gamemode " + (client.gameMode == null ? "n/a"
					: client.gameMode.getPlayerMode().getName()));
			return lines;
		}
	}
}
