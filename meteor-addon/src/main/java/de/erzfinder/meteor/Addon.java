package de.erzfinder.meteor;

import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.world.item.Items;

/** Meteor-Addon: der Erzfinder als Modul "erzfinder" in der Kategorie "Erzfinder". */
public class Addon extends MeteorAddon {
	public static final Category CATEGORY = new Category("Erzfinder", Items.DIAMOND_ORE::getDefaultInstance);

	@Override
	public void onInitialize() {
		new ErzfinderClient().onInitializeClient();
		Modules.get().add(new ErzfinderModule());
	}

	@Override
	public void onRegisterCategories() {
		Modules.registerCategory(CATEGORY);
	}

	@Override
	public String getPackage() {
		return "de.erzfinder.meteor";
	}

	@Override
	public GithubRepo getRepo() {
		return new GithubRepo("Joni231", "erzfinder");
	}
}
