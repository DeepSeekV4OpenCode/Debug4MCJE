package dev.debug4j.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.debug4j.Debug4J;
import dev.debug4j.config.ConfigSchema;
import dev.debug4j.log.LogLevel;
import dev.debug4j.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Builds vanilla widgets for annotated config fields. */
public final class OptionControls {
	private OptionControls() {
	}

	public record Row(ConfigSchema.Def def, AbstractWidget widget) {
	}

	public static AbstractWidget build(ConfigSchema.Def def, int x, int y, int width, int height,
			Consumer<ConfigSchema.Def> changed, Runnable openColorPicker) {
		Field field = def.field();
		Class<?> type = field.getType();
		Component label = Component.translatable(def.labelKey());
		AbstractWidget widget;

		if (type == boolean.class) {
			boolean value = (boolean) get(def);
			CycleButton<Boolean> button = CycleButton.onOffBuilder(value)
					.create(x, y, width, height, label, (btn, val) -> {
						set(def, val);
						changed.accept(def);
					});
			widget = button;
		} else if (type == int.class && def.option().color()) {
			Button button = Button.builder(Component.literal(TextUtil.hex((int) get(def))), b -> openColorPicker.run())
					.bounds(x, y, width, height)
					.build();
			widget = button;
		} else if (type == int.class && def.option().keybind()) {
			widget = new KeybindButton(x, y, width, height, (int) get(def), code -> {
				set(def, code);
				changed.accept(def);
			});
		} else if ((type == int.class || type == float.class) && def.option().max() > def.option().min()) {
			widget = new NumberSlider(def, x, y, width, height, () -> changed.accept(def));
		} else if (type == String.class) {
			EditBox box = new EditBox(Minecraft.getInstance().font, x, y, width, height, label);
			box.setValue(String.valueOf(get(def)));
			box.setResponder(value -> {
				set(def, value);
				changed.accept(def);
			});
			box.setTooltip(Tooltip.create(Component.translatable(def.tooltipKey())));
			return box;
		} else if (type.isEnum()) {
			Object[] values = type.getEnumConstants();
			Object current = get(def);
			if (type == LogLevel.class) {
				@SuppressWarnings("unchecked")
				CycleButton<LogLevel> button = CycleButton.builder((LogLevel level) -> Component.literal(level.name()),
								LogLevel.INFO)
						.withValues(LogLevel.values())
						.create(x, y, width, height, label, (btn, val) -> {
							set(def, val);
							changed.accept(def);
						});
				button.setValue((LogLevel) current);
				widget = button;
			} else {
				widget = Button.builder(Component.literal(String.valueOf(current)), b -> {
				}).bounds(x, y, width, height).build();
			}
		} else {
			EditBox box = new EditBox(Minecraft.getInstance().font, x, y, width, height, label);
			box.setValue(String.valueOf(get(def)));
			box.setResponder(value -> {
				set(def, value);
				changed.accept(def);
			});
			return box;
		}

		widget.setTooltip(Tooltip.create(Component.translatable(def.tooltipKey())));
		return widget;
	}

	public static Object get(ConfigSchema.Def def) {
		try {
			return def.field().get(def.owner());
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	public static void set(ConfigSchema.Def def, Object value) {
		try {
			Field field = def.field();
			if (field.getType() == int.class && value instanceof Number number) {
				field.setInt(def.owner(), number.intValue());
			} else if (field.getType() == float.class && value instanceof Number number) {
				field.setFloat(def.owner(), number.floatValue());
			} else if (field.getType() == double.class && value instanceof Number number) {
				field.setDouble(def.owner(), number.doubleValue());
			} else {
				field.set(def.owner(), value);
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	public static void reset(ConfigSchema.Def def) {
		set(def, def.defaultValue());
		Debug4J.CONFIG.markDirty();
		Debug4J.applyKeys();
	}

	/** Slider backed by a reflected numeric config field. */
	public static final class NumberSlider extends AbstractSliderButton {
		private final ConfigSchema.Def def;
		private final double min;
		private final double max;
		private final boolean integer;
		private final Runnable changed;

		public NumberSlider(ConfigSchema.Def def, int x, int y, int width, int height, Runnable changed) {
			super(x, y, width, height, Component.empty(), 0);
			this.def = def;
			this.min = def.option().min();
			this.max = def.option().max();
			this.integer = def.field().getType() == int.class;
			this.changed = changed;
			double value = ((Number) get(def)).doubleValue();
			setValue((value - min) / (max - min));
		}

		private double current() {
			double normalized = Math.max(0, Math.min(1, value));
			return min + normalized * (max - min);
		}

		@Override
		protected void updateMessage() {
			if (def == null) return;
			double current = current();
			String text = integer ? String.valueOf((int) Math.round(current)) : TextUtil.fmt(current, 2);
			setMessage(Component.literal(text));
		}

		@Override
		protected void applyValue() {
			if (def == null) return;
			double current = current();
			Object value = integer ? (int) Math.round(current) : (float) current;
			set(def, value);
			if (changed != null) changed.run();
		}
	}

	/** Button that captures the next key press. */
	public static final class KeybindButton extends AbstractButton {
		private final IntConsumer setter;
		private boolean capturing;
		private int code;

		public KeybindButton(int x, int y, int width, int height, int code, IntConsumer setter) {
			super(x, y, width, height, Component.literal(TextUtil.keyName(code)));
			this.code = code;
			this.setter = setter;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			capturing = !capturing;
			setMessage(Component.literal(capturing ? "> press a key <" : TextUtil.keyName(code)));
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			// Keep the normal vanilla button frame and only replace the label.
			extractDefaultSprite(graphics);
			graphics.centeredText(Minecraft.getInstance().font, getMessage(),
					getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, 0xFFFFFFFF);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			output.add(NarratedElementType.TITLE, getMessage());
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (!capturing) return super.keyPressed(event);
			if (event.key() == InputConstants.KEY_ESCAPE) {
				code = -1;
			} else {
				code = event.key();
			}
			capturing = false;
			setMessage(Component.literal(TextUtil.keyName(code)));
			setter.accept(code);
			return true;
		}
	}
}
