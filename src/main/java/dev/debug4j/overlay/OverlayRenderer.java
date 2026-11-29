package dev.debug4j.overlay;

import dev.debug4j.Debug4J;
import dev.debug4j.config.Config;
import dev.debug4j.util.TextUtil;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * In-world debug overlays. All information comes from the vanilla client:
 * loaded chunks, entities, block states and light data. Nothing is requested
 * from the server and nothing is written to the world.
 */
public final class OverlayRenderer {
	private static final int CHUNK_COLOR = 0x804FC3F7;
	private static final int HITBOX_COLOR = 0xCC66BB6A;
	private static final int COLLISION_COLOR = 0xCCFFB74D;
	private static final int PATH_COLOR = 0xCCBA68C8;
	private static final int STRUCTURE_COLOR = 0xCCFFD54F;
	private static final int SPAWN_COLOR = 0xCC4DD0E1;

	private final Minecraft client = Minecraft.getInstance();
	private final Map<UUID, Deque<Vec3>> paths = new HashMap<>();
	private final List<StructureBox> structures = new ArrayList<>();
	private final List<LightSpot> lightSpots = new ArrayList<>();
	private int structureTicks;
	private int lightTicks;
	private int tickCounter;

	public void tick(Minecraft client) {
		Config config = Debug4J.CONFIG.get();
		if (client.level == null || client.player == null) {
			paths.clear();
			structures.clear();
			return;
		}
		tickCounter++;
		if (config.overlays.entityPaths) {
			updatePaths(config.overlays.entityPathRange, config.overlays.entityPathLength);
		} else if (!paths.isEmpty()) {
			paths.clear();
		}
		if (config.overlays.structureOutlines) {
			if (++structureTicks >= config.overlays.structureRefreshTicks || structures.isEmpty()) {
				structureTicks = 0;
				refreshStructures(config.overlays.structureRadius);
			}
		} else if (!structures.isEmpty()) {
			structures.clear();
		}
		if (config.overlays.lightOverlay) {
			if (++lightTicks >= config.overlays.lightRefreshTicks || lightSpots.isEmpty()) {
				lightTicks = 0;
				refreshLightSpots(config.overlays);
			}
		} else if (!lightSpots.isEmpty()) {
			lightSpots.clear();
		}
	}

	private void updatePaths(int range, int maxLength) {
		if (client.level == null || client.player == null) return;
		Vec3 center = client.player.position();
		double rangeSq = (double) range * range;
		Map<UUID, Deque<Vec3>> next = new HashMap<>();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity == client.player || entity.distanceToSqr(center) > rangeSq) continue;
			Deque<Vec3> history = paths.computeIfAbsent(entity.getUUID(), ignored -> new ArrayDeque<>());
			history.addLast(entity.position());
			while (history.size() > maxLength) history.removeFirst();
			next.put(entity.getUUID(), history);
		}
		paths.clear();
		paths.putAll(next);
	}

	private void refreshStructures(int radius) {
		structures.clear();
		if (client.level == null || client.player == null) return;
		ChunkPos center = client.player.chunkPosition();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				LevelChunk chunk = client.level.getChunk(center.x() + dx, center.z() + dz);
				if (chunk == null) continue;
				for (StructureStart start : chunk.getAllStarts().values()) {
					if (start == null || !start.isValid()) continue;
					BoundingBox box = start.getBoundingBox();
					String name = TextUtil.shortId(String.valueOf(start.getStructure()));
					structures.add(new StructureBox(box, name));
				}
			}
		}
	}

	public void render(LevelRenderContext context) {
		Config config = Debug4J.CONFIG.get();
		if (!config.general.enabled) return;
		Config.Overlays overlays = config.overlays;
		if (!(overlays.chunkBorders || overlays.lightOverlay || overlays.hitboxes || overlays.entityPaths
				|| overlays.collisionBoxes || overlays.blockStateLabel || overlays.structureOutlines
				|| overlays.spawnChunks || overlays.entityLabels)) {
			return;
		}
		ClientLevel level = client.level;
		if (level == null || client.player == null) return;

		DrawableGizmoPrimitives gizmos = new DrawableGizmoPrimitives();
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float lineWidth = Math.max(0.5f, overlays.lineWidth);

		if (overlays.chunkBorders) drawChunkBorders(gizmos, level, lineWidth);
		if (overlays.lightOverlay) drawLightOverlay(gizmos);
		if (overlays.hitboxes) drawHitboxes(gizmos, level, lineWidth);
		if (overlays.entityPaths) drawPaths(gizmos, camera, lineWidth);
		if (overlays.collisionBoxes) drawCollisions(gizmos, level, overlays, lineWidth);
		if (overlays.blockStateLabel) drawBlockStateLabel(gizmos, level);
		if (overlays.structureOutlines) drawStructures(gizmos, lineWidth);
		if (overlays.spawnChunks) drawSpawnChunks(gizmos, level, lineWidth);
		if (overlays.entityLabels) drawEntityLabels(gizmos, level);

		if (!gizmos.isEmpty()) {
			gizmos.submit(context.submitNodeCollector(), context.levelState().cameraRenderState, false);
		}
	}

	private void drawChunkBorders(DrawableGizmoPrimitives gizmos, ClientLevel level, float width) {
		ChunkPos center = client.player.chunkPosition();
		int radius = Debug4J.CONFIG.get().overlays.chunkBorderRadius;
		int minY = level.getMinY();
		int maxY = level.getMinY() + level.getHeight();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int x = (center.x() + dx) << 4;
				int z = (center.z() + dz) << 4;
				if (dx == 0 && dz == 0) {
					box(gizmos, new AABB(x, minY, z, x + 16, maxY, z + 16), CHUNK_COLOR, width);
				} else {
					double y = Math.floor(client.player.getY());
					box(gizmos, new AABB(x, y, z, x + 16, y + 1, z + 16), CHUNK_COLOR, width);
				}
			}
		}
	}

	private void refreshLightSpots(Config.Overlays cfg) {
		lightSpots.clear();
		if (client.level == null || client.player == null) return;
		BlockPos center = client.player.blockPosition();
		int radius = cfg.lightRadius;
		int threshold = cfg.lightThreshold;
		int minY = client.level.getMinY();
		int maxY = client.level.getMinY() + client.level.getHeight() - 1;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int x = center.getX() + dx;
				int z = center.getZ() + dz;
				int y = client.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (y <= minY || y > maxY) continue;
				BlockPos pos = new BlockPos(x, y, z);
				BlockPos below = pos.below();
				BlockState state = client.level.getBlockState(below);
				if (state.isAir() || !client.level.getBlockState(pos).isAir()) continue;
				int block = client.level.getLightEngine().getLayerListener(LightLayer.BLOCK).getLightValue(below);
				int sky = client.level.getLightEngine().getLayerListener(LightLayer.SKY).getLightValue(below);
				if (block > threshold) continue;
				int color = sky < 8 ? 0x66FF5252 : 0x66FFD740;
				lightSpots.add(new LightSpot(x, y, z, color));
			}
		}
	}

	private void drawLightOverlay(DrawableGizmoPrimitives gizmos) {
		for (LightSpot spot : lightSpots) {
			double y0 = spot.y() + 0.02;
			gizmos.addQuad(new Vec3(spot.x(), y0, spot.z()), new Vec3(spot.x() + 1, y0, spot.z()),
					new Vec3(spot.x() + 1, y0, spot.z() + 1), new Vec3(spot.x(), y0, spot.z() + 1), spot.color());
		}
	}

	private void drawHitboxes(DrawableGizmoPrimitives gizmos, ClientLevel level, float width) {
		Vec3 center = client.player.position();
		for (Entity entity : level.entitiesForRendering()) {
			if (entity == client.player) continue;
			if (entity.distanceToSqr(center) > 48 * 48) continue;
			box(gizmos, entity.getBoundingBox(), HITBOX_COLOR, width);
		}
	}

	private void drawPaths(DrawableGizmoPrimitives gizmos, Vec3 camera, float width) {
		for (Deque<Vec3> history : paths.values()) {
			Vec3 previous = null;
			for (Vec3 point : history) {
				if (previous != null && previous.distanceToSqr(camera) < 128 * 128) {
					gizmos.addLine(previous.add(0, 0.1, 0), point.add(0, 0.1, 0), PATH_COLOR, width);
				}
				previous = point;
			}
		}
	}

	private void drawCollisions(DrawableGizmoPrimitives gizmos, ClientLevel level, Config.Overlays cfg, float width) {
		BlockPos center = client.player.blockPosition();
		int radius = cfg.collisionRadius;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dy = -3; dy <= 3; dy++) {
				for (int dz = -radius; dz <= radius; dz++) {
					BlockPos pos = center.offset(dx, dy, dz);
					BlockState state = level.getBlockState(pos);
					if (state.isAir()) continue;
					var shape = state.getCollisionShape(level, pos);
					if (shape.isEmpty()) continue;
					for (AABB box : shape.toAabbs()) {
						box(gizmos, box.move(pos), COLLISION_COLOR, width);
					}
				}
			}
		}
	}

	private void drawBlockStateLabel(DrawableGizmoPrimitives gizmos, ClientLevel level) {
		if (!(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		String label = TextUtil.shortId(state.getBlock().getName().getString()) + " "
				+ pos.getX() + " " + pos.getY() + " " + pos.getZ();
		BlockEntity blockEntity = level.getBlockEntity(pos);
		if (blockEntity != null) {
			label += " [" + TextUtil.shortId(blockEntity.getType().toString()) + "]";
		}
		gizmos.addText(Vec3.atCenterOf(pos).add(0, 1.1, 0), label,
				TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale(0.6f));
	}

	private void drawStructures(DrawableGizmoPrimitives gizmos, float width) {
		for (StructureBox structure : structures) {
			BoundingBox box = structure.box();
			AABB aabb = AABB.of(box);
			box(gizmos, aabb, STRUCTURE_COLOR, width);
			gizmos.addText(new Vec3(aabb.getCenter().x, aabb.maxY + 0.5, aabb.getCenter().z),
					structure.name(), TextGizmo.Style.forColorAndCentered(STRUCTURE_COLOR).withScale(0.7f));
		}
	}

	private void drawSpawnChunks(DrawableGizmoPrimitives gizmos, ClientLevel level, float width) {
		var respawn = level.getRespawnData();
		if (respawn == null || !respawn.dimension().equals(level.dimension())) return;
		BlockPos spawn = respawn.pos();
		int centerX = spawn.getX() >> 4;
		int centerZ = spawn.getZ() >> 4;
		int y = spawn.getY();
		for (int dx = -10; dx <= 10; dx++) {
			for (int dz = -10; dz <= 10; dz++) {
				if (Math.abs(dx) != 10 && Math.abs(dz) != 10 && dx != 0 && dz != 0) continue;
				int x = (centerX + dx) << 4;
				int z = (centerZ + dz) << 4;
				box(gizmos, new AABB(x, y, z, x + 16, y + 1, z + 16), SPAWN_COLOR, width);
			}
		}
	}

	private void drawEntityLabels(DrawableGizmoPrimitives gizmos, ClientLevel level) {
		Vec3 center = client.player.position();
		for (Entity entity : level.entitiesForRendering()) {
			if (entity == client.player || entity.distanceToSqr(center) > 32 * 32) continue;
			String label = entity.getType().toShortString();
			if (entity instanceof LivingEntity living && living.getHealth() < living.getMaxHealth()) {
				label += " " + TextUtil.fmt(living.getHealth(), 0) + "/" + TextUtil.fmt(living.getMaxHealth(), 0);
			}
			gizmos.addText(entity.position().add(0, entity.getBbHeight() + 0.4, 0), label,
					TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale(0.5f));
		}
	}

	/** Draws the twelve edges of an axis-aligned box. */
	private void box(DrawableGizmoPrimitives gizmos, AABB box, int color, float width) {
		Vec3[] corners = new Vec3[]{
				new Vec3(box.minX, box.minY, box.minZ),
				new Vec3(box.maxX, box.minY, box.minZ),
				new Vec3(box.maxX, box.minY, box.maxZ),
				new Vec3(box.minX, box.minY, box.maxZ),
				new Vec3(box.minX, box.maxY, box.minZ),
				new Vec3(box.maxX, box.maxY, box.minZ),
				new Vec3(box.maxX, box.maxY, box.maxZ),
				new Vec3(box.minX, box.maxY, box.maxZ)
		};
		int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4},
				{0, 4}, {1, 5}, {2, 6}, {3, 7}};
		for (int[] edge : edges) {
			gizmos.addLine(corners[edge[0]], corners[edge[1]], color, width);
		}
	}

	private record StructureBox(BoundingBox box, String name) {
	}

	private record LightSpot(int x, int y, int z, int color) {
	}
}
