package de.erzfinder.meteor;

import meteordevelopment.meteorclient.systems.modules.Module;

/** Meteor-Modul: an = Erze berechnen und anzeigen, aus = Pause. Die Befehle (/erzfinder ...) gehen immer. */
public class ErzfinderModule extends Module {
	public ErzfinderModule() {
		super(Addon.CATEGORY, "erzfinder", "Rechnet aus dem Welt-Seed aus, wo Erze liegen, und zeigt die naechsten an. Seed setzen mit /erzfinder seed <seed>.");
	}

	@Override
	public void onActivate() {
		ErzfinderClient.active = true;
	}

	@Override
	public void onDeactivate() {
		ErzfinderClient.active = false;
	}
}
