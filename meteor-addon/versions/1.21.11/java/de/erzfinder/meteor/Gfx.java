package de.erzfinder.meteor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Zeichenflaeche (Minecraft 1.21.11). */
public final class Gfx {
	public final GuiGraphics g;

	public Gfx(GuiGraphics g) {
		this.g = g;
	}

	public void text(Font f, String s, int x, int y, int color) {
		g.drawString(f, s, x, y, color);
	}

	public void text(Font f, Component s, int x, int y, int color) {
		g.drawString(f, s, x, y, color);
	}

	public void centeredText(Font f, String s, int x, int y, int color) {
		g.drawCenteredString(f, s, x, y, color);
	}

	public void centeredText(Font f, Component s, int x, int y, int color) {
		g.drawCenteredString(f, s, x, y, color);
	}

	public void fill(int x1, int y1, int x2, int y2, int color) {
		g.fill(x1, y1, x2, y2, color);
	}

	public int guiWidth() {
		return g.guiWidth();
	}

	public int guiHeight() {
		return g.guiHeight();
	}
}
