package de.erzfinder.meteor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Basis fuer alle Menues (Minecraft 1.21.11): erst Minecraft zeichnen lassen, dann draw(). */
public abstract class VScreen extends Screen {
	protected VScreen(Component title) {
		super(title);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		draw(new Gfx(g), mouseX, mouseY, delta);
	}

	protected void draw(Gfx g, int mouseX, int mouseY, float delta) {
	}
}
