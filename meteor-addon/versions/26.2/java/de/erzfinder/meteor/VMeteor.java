package de.erzfinder.meteor;

import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.systems.modules.Category;
import net.minecraft.world.item.Item;

/** Meteor-Anpassung (Minecraft 26.2). */
public final class VMeteor {
	private VMeteor() {
	}

	public static Gfx gfx(Render2DEvent e) {
		return new Gfx(e.graphics);
	}

	public static Category category(String name, Item icon) {
		return new Category(name, icon::getDefaultInstance);
	}
}
