package dev.debug4j.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/** One movable debug-HUD panel. Subclasses only provide text lines. */
public abstract class HudWidget {
	public final String id;
	public final String titleKey;
	protected final Minecraft client = Minecraft.getInstance();

	protected HudWidget(String id, String titleKey) {
		this.id = id;
		this.titleKey = titleKey;
	}

	public abstract List<String> lines();

	public int defaultXPercent() {
		return 1;
	}

	public int defaultYPercent() {
		return 1;
	}

	public boolean defaultEnabled() {
		return true;
	}

	public int graphHeight() {
		return 0;
	}

	public void renderGraph(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
	}

	public String title() {
		String translated = Component.translatable(titleKey).getString();
		return translated.equals(titleKey) ? id : translated;
	}
}
