package dev.debug4j.gui;

import dev.debug4j.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/** Small RGB colour picker used by the colour options. */
public final class ColorPickerScreen extends Screen {
	private final Screen parent;
	private final IntConsumer onPick;
	private int red;
	private int green;
	private int blue;

	public ColorPickerScreen(Screen parent, int color, IntConsumer onPick) {
		super(Component.translatable("debug4j.color.title"));
		this.parent = parent;
		this.onPick = onPick;
		this.red = (color >> 16) & 0xFF;
		this.green = (color >> 8) & 0xFF;
		this.blue = color & 0xFF;
	}

	@Override
	protected void init() {
		int centerX = this.width / 2;
		int sliderWidth = 180;
		int x = centerX - sliderWidth / 2;
		int y = this.height / 2 - 10;
		addRenderableWidget(new ChannelSlider(x, y, sliderWidth, 20, "R", red, value -> red = value));
		addRenderableWidget(new ChannelSlider(x, y + 26, sliderWidth, 20, "G", green, value -> green = value));
		addRenderableWidget(new ChannelSlider(x, y + 52, sliderWidth, 20, "B", blue, value -> blue = value));
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> apply())
				.bounds(centerX - 100, y + 90, 96, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> close())
				.bounds(centerX + 4, y + 90, 96, 20).build());
	}

	private int color() {
		return (red << 16) | (green << 8) | blue;
	}

	private void apply() {
		onPick.accept(color());
		close();
	}

	private void close() {
		if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		graphics.centeredText(this.font, this.title, this.width / 2, 30, 0xFFFFFFFF);
		int preview = color();
		int boxSize = 42;
		int bx = this.width / 2 - boxSize / 2;
		int by = 44;
		graphics.fill(bx - 2, by - 2, bx + boxSize + 2, by + boxSize + 2, 0xFFFFFFFF);
		graphics.fill(bx, by, bx + boxSize, by + boxSize, 0xFF000000 | preview);
		graphics.centeredText(this.font, TextUtil.hex(preview), this.width / 2, by + boxSize + 6, 0xFFFFFFFF);
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static final class ChannelSlider extends AbstractSliderButton {
		private final String channel;
		private final java.util.function.IntConsumer setter;

		private ChannelSlider(int x, int y, int width, int height, String channel, int value,
				java.util.function.IntConsumer setter) {
			super(x, y, width, height, Component.empty(), value / 255.0);
			this.channel = channel;
			this.setter = setter;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(channel + ": " + Math.round(value * 255)));
		}

		@Override
		protected void applyValue() {
			setter.accept((int) Math.round(value * 255));
		}
	}
}
