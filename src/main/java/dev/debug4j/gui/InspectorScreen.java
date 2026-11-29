package dev.debug4j.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Client-side entity and block inspector. */
public final class InspectorScreen extends Screen {
	private static final int LIST_TOP = 56;
	private static final int LIST_WIDTH = 230;

	private final Screen parent;
	private EditBox search;
	private String searchText = "";
	private List<Entity> entities = List.of();
	private UUID selected;
	private int scroll;
	private int ticks;

	public InspectorScreen(Screen parent) {
		super(Component.translatable("debug4j.inspector.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int right = this.width - 6;
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(right - 60, 6, 60, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.console.config"),
						b -> this.minecraft.gui.setScreen(new Debug4JScreen(this)))
				.bounds(right - 124, 6, 60, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.inspector.refresh"), b -> refresh())
				.bounds(right - 180, 6, 52, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("debug4j.inspector.copy"), b -> copyDetails())
				.bounds(right - 236, 6, 52, 20).build());

		search = new EditBox(this.font, 10, 30, LIST_WIDTH, 18, Component.translatable("debug4j.inspector.search"));
		search.setValue(searchText);
		search.setHint(Component.translatable("debug4j.inspector.search"));
		search.setResponder(value -> searchText = value);
		addRenderableWidget(search);
	}

	@Override
	public void tick() {
		if (++ticks % 20 == 0) refresh();
	}

	private void refresh() {
		if (this.minecraft.level == null || this.minecraft.player == null) {
			entities = List.of();
			return;
		}
		Vec3 center = this.minecraft.player.position();
		List<Entity> list = new ArrayList<>();
		for (Entity entity : this.minecraft.level.entitiesForRendering()) {
			if (entity == this.minecraft.player) continue;
			if (entity.distanceToSqr(center) > 96 * 96) continue;
			String name = entity.getName().getString().toLowerCase(Locale.ROOT);
			if (!searchText.isBlank() && !name.contains(searchText.toLowerCase(Locale.ROOT))
					&& !entity.getType().toShortString().toLowerCase(Locale.ROOT)
					.contains(searchText.toLowerCase(Locale.ROOT))) {
				continue;
			}
			list.add(entity);
		}
		list.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(center)));
		entities = list;
		if (selected != null && list.stream().noneMatch(entity -> entity.getUUID().equals(selected))) {
			selected = null;
		}
	}

	private Entity selectedEntity() {
		if (selected == null) return null;
		for (Entity entity : entities) {
			if (entity.getUUID().equals(selected)) return entity;
		}
		return null;
	}

	private void copyDetails() {
		Entity entity = selectedEntity();
		if (entity == null) return;
		this.minecraft.keyboardHandler.setClipboard(String.join("\n", details(entity)));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		graphics.text(this.font, this.title, 10, 12, 0xFFFFFFFF, true);

		int listX = 10;
		int listY = LIST_TOP;
		int listH = this.height - LIST_TOP - 10;
		graphics.fill(listX, listY, listX + LIST_WIDTH, listY + listH, 0x90000000);

		int lineHeight = Math.max(9, this.font.lineHeight) + 2;
		int rows = Math.max(1, (listH - 8) / lineHeight);
		int start = Math.min(scroll, Math.max(0, entities.size() - rows));
		int end = Math.min(entities.size(), start + rows);
		graphics.enableScissor(listX + 2, listY + 2, listX + LIST_WIDTH - 2, listY + listH - 2);
		for (int i = start; i < end; i++) {
			Entity entity = entities.get(i);
			int y = listY + 4 + (i - start) * lineHeight;
			if (selected != null && entity.getUUID().equals(selected)) {
				graphics.fill(listX + 2, y - 1, listX + LIST_WIDTH - 2, y + lineHeight - 2, 0x40FFFFFF);
			}
			String line = entity.getType().toShortString() + "  " + TextUtil.truncate(entity.getName().getString(), 22);
			graphics.text(this.font, TextUtil.truncateToWidth(this.font, line, LIST_WIDTH - 10),
					listX + 5, y, 0xFFFFFFFF, false);
		}
		graphics.disableScissor();
		if (entities.isEmpty()) {
			graphics.centeredText(this.font, Component.translatable("debug4j.inspector.empty"),
					listX + LIST_WIDTH / 2, listY + listH / 2, 0xFFA0A0A0);
		}

		int detailX = listX + LIST_WIDTH + 8;
		int detailW = this.width - detailX - 10;
		graphics.fill(detailX, listY, detailX + detailW, listY + listH, 0x90000000);
		Entity entity = selectedEntity();
		int y = listY + 8;
		if (entity == null) {
			graphics.text(this.font, Component.translatable("debug4j.inspector.select"), detailX + 8, y,
					0xFFA0A0A0, false);
		} else {
			for (String line : details(entity)) {
				graphics.text(this.font, TextUtil.truncateToWidth(this.font, line, detailW - 16),
						detailX + 8, y, 0xFFFFFFFF, false);
				y += Math.max(10, this.font.lineHeight + 1);
			}
		}

		graphics.text(this.font, Component.translatable("debug4j.inspector.count", entities.size()).getString(),
				listX, listY - 12, 0xFFA0A0A0, false);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private List<String> details(Entity entity) {
		List<String> lines = new ArrayList<>();
		Vec3 pos = entity.position();
		Vec3 motion = entity.getDeltaMovement();
		double distance = this.minecraft.player == null ? 0 : entity.distanceTo(this.minecraft.player);
		lines.add("type: " + entity.getType().toShortString());
		lines.add("name: " + entity.getName().getString());
		lines.add("uuid: " + entity.getStringUUID());
		lines.add("pos: " + TextUtil.fmt(pos.x, 3) + " / " + TextUtil.fmt(pos.y, 3) + " / "
				+ TextUtil.fmt(pos.z, 3));
		lines.add("block: " + entity.blockPosition().getX() + " " + entity.blockPosition().getY()
				+ " " + entity.blockPosition().getZ());
		lines.add("chunk: " + entity.chunkPosition().x() + " " + entity.chunkPosition().z());
		lines.add("motion: " + TextUtil.fmt(motion.x, 3) + " / " + TextUtil.fmt(motion.y, 3)
				+ " / " + TextUtil.fmt(motion.z, 3));
		lines.add("speed: " + TextUtil.fmt(motion.length() * 20, 2) + " b/s");
		lines.add("distance: " + TextUtil.fmt(distance, 2) + " blocks");
		lines.add("hitbox: " + TextUtil.fmt(entity.getBbWidth(), 2) + " x "
				+ TextUtil.fmt(entity.getBbHeight(), 2));
		lines.add("pose: " + entity.getPose().name().toLowerCase(Locale.ROOT)
				+ "  onGround: " + entity.onGround());
		lines.add("fire: " + entity.isOnFire() + "  invisible: " + entity.isInvisible()
				+ "  air: " + entity.getAirSupply() + "/" + entity.getMaxAirSupply());
		if (entity instanceof LivingEntity living) {
			lines.add("health: " + TextUtil.fmt(living.getHealth(), 1) + " / "
					+ TextUtil.fmt(living.getMaxHealth(), 1)
					+ "  absorption: " + TextUtil.fmt(living.getAbsorptionAmount(), 1));
			lines.add("armor: " + living.getArmorValue() + "  baby: " + living.isBaby());
			if (living.isDeadOrDying()) lines.add("state: dying");
		}
		if (entity instanceof Player player) {
			lines.add("gamemode: " + (this.minecraft.gameMode == null ? "n/a"
					: this.minecraft.gameMode.getPlayerMode().name().toLowerCase(Locale.ROOT)));
			lines.add("ping: " + ping(player));
		}
		if (entity.getVehicle() != null) {
			lines.add("vehicle: " + entity.getVehicle().getType().toShortString());
		}
		if (!entity.getPassengers().isEmpty()) {
			lines.add("passengers: " + entity.getPassengers().size());
		}
		lines.add("");
		lines.add(Component.translatable("debug4j.inspector.block_header").getString());
		if (this.minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			BlockState state = this.minecraft.level == null ? null
					: this.minecraft.level.getBlockState(hit.getBlockPos());
			lines.add("block: " + (state == null ? "n/a" : state.getBlock().getName().getString()));
			lines.add("pos: " + hit.getBlockPos().getX() + " " + hit.getBlockPos().getY()
					+ " " + hit.getBlockPos().getZ());
			BlockEntity blockEntity = this.minecraft.level == null ? null
					: this.minecraft.level.getBlockEntity(hit.getBlockPos());
			lines.add("block entity: " + (blockEntity == null ? "none"
					: TextUtil.shortId(blockEntity.getType().toString())));
		} else {
			lines.add(Component.translatable("debug4j.inspector.no_block").getString());
		}
		return lines;
	}

	private String ping(Player player) {
		if (this.minecraft.getConnection() == null) return "n/a";
		var info = this.minecraft.getConnection().getPlayerInfo(player.getUUID());
		return info == null ? "n/a" : info.getLatency() + " ms";
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.x() >= 10 && event.x() <= 10 + LIST_WIDTH
				&& event.y() >= LIST_TOP) {
			int lineHeight = Math.max(9, this.font.lineHeight) + 2;
			int rows = Math.max(1, (this.height - LIST_TOP - 18) / lineHeight);
			int start = Math.min(scroll, Math.max(0, entities.size() - rows));
			int index = start + (int) ((event.y() - LIST_TOP - 4) / lineHeight);
			if (index >= start && index < entities.size()) {
				selected = entities.get(index).getUUID();
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (mouseX <= 10 + LIST_WIDTH && mouseY >= LIST_TOP) {
			int lineHeight = Math.max(9, this.font.lineHeight) + 2;
			int rows = Math.max(1, (this.height - LIST_TOP - 18) / lineHeight);
			int max = Math.max(0, entities.size() - rows);
			scroll = Math.max(0, Math.min(max, scroll + (int) Math.round(scrollY * 3)));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
