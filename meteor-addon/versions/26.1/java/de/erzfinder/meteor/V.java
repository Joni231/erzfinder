package de.erzfinder.meteor;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import java.util.function.Consumer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.inventory.ContainerInput;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

/** Versions-Anpassung fuer Minecraft 26.1. Der restliche Code ist fuer alle Versionen gleich. */
public final class V {
	/** "Der Client hat geschwungen" heisst je nach Version anders. */
	public static final net.minecraft.world.InteractionResult.SwingSource CLIENT_SWING = net.minecraft.world.InteractionResult.SwingSource.CLIENT;

	private V() {
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static Screen screen() {
		return mc().screen;
	}

	public static void setScreen(Screen s) {
		mc().setScreen(s);
	}

	public static void chat(Component c) {
		LocalPlayer p = mc().player;
		if (p != null) p.sendSystemMessage(c);
	}

	/** Schlag-Animation (Hauptand). */
	public static void swingAttack(LocalPlayer p) {
		p.swing(InteractionHand.MAIN_HAND);
	}

	/** Benutzen-Animation; stack = Item VOR dem Benutzen. */
	public static void swingUse(LocalPlayer p, InteractionHand hand, ItemStack stack) {
		p.swing(hand);
	}

	/** Nach dem Benutzen eines Items (nur 26.3 kennt das). */
	public static void itemUsed(LocalPlayer p, InteractionHand hand) {
		
	}

	/** Schlag-Paket an den Server (nur 26.3 kennt das). */
	public static void punch(LocalPlayer p) {
		
	}

	public static void click(int containerId, int slot, int button, InvClick type, Player p) {
		mc().gameMode.handleContainerInput(containerId, slot, button, switch (type) {
			case PICKUP -> ContainerInput.PICKUP;
			case QUICK_MOVE -> ContainerInput.QUICK_MOVE;
			case SWAP -> ContainerInput.SWAP;
			case THROW -> ContainerInput.THROW;
		}, p);
	}

	/** Taste anlegen und registrieren. letter = Standardtaste (A-Z), 0 = keine. */
	public static KeyMapping key(String name, char letter, KeyMapping.Category cat) {
		int code = letter == 0 ? InputConstants.UNKNOWN.getValue() : Character.toUpperCase(letter);
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, InputConstants.Type.KEYSYM, code, cat));
	}

	/** HUD-Element registrieren. */
	public static void hud(Identifier id, Consumer<Gfx> draw) {
		HudElementRegistry.addLast(id, (g, delta) -> draw.accept(new Gfx(g)));
	}

	/** Text ueber der Hotbar. */
	public static void overlay(Component c) {
		mc().gui.setOverlayMessage(c, false);
	}

	/** Nachricht nur im eigenen Chat (auch ohne Spieler). */
	public static void systemChat(Component c) {
		LocalPlayer p = mc().player;
		if (p != null) p.sendSystemMessage(c);
	}

	/** Inhalt eines Shulkers o. Ae. als normale Stapel. */
	public static java.util.List<ItemStack> containerItems(ItemStack box) {
		java.util.List<ItemStack> out = new java.util.ArrayList<>();
		var c = box.get(net.minecraft.core.component.DataComponents.CONTAINER);
		if (c == null) return out;
		for (var t : c.nonEmptyItems()) out.add(t.create());
		return out;
	}
}
