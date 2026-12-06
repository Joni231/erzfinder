package de.erzfinder.meteor;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * Erzfinder: Seed eingeben -> die Mod rechnet aus, wo Erze generiert wurden,
 * prueft in der echten Welt, ob sie noch da sind, und zeigt die naechsten an.
 */
public class ErzfinderClient {
	public static final Logger LOGGER = LoggerFactory.getLogger("erzfinder");

	private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
	/** So viele Millisekunden pro Tick darf das Nachrechnen hoechstens dauern (gegen Ruckler). */
	private static final long TIME_BUDGET_NANOS = 4_000_000L;

	private final ErzConfig config = new ErzConfig();
	private volatile OreRegistry registry;
	private OreSimulator simulator;

	private Long seed;
	private boolean seedFromSingleplayer;
	private ClientLevel lastLevel;
	private final Map<Long, List<OreSimulator.Vein>> cache = new HashMap<>();
	private int[][] spiral = new int[0][];
	private int spiralRadius = -1;
	private int tickCounter;
	private boolean errorLogged;

	/** Ein Fund fuer Liste und Anzeige. */
	private record Found(OreSimulator.Vein vein, BlockPos nearest, double distance,
						 OreSimulator.Status status, int remaining) {}

	/** Vom Meteor-Modul gesteuert: nur wenn an, wird gerechnet und angezeigt. */
	public static volatile boolean active = false;

	public void onInitializeClient() {
		config.load();

		// Minecrafts Weltgenerierungs-Daten im Hintergrund laden (dauert ca. 1 Sekunde)
		CompletableFuture.supplyAsync(OreRegistry::load).whenComplete((reg, error) -> {
			if (error != null) {
				LOGGER.error("[Erzfinder] Konnte Erz-Daten nicht laden", error);
			} else {
				simulator = new OreSimulator(reg);
				registry = reg;
			}
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> registerCommands(dispatcher));
		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> onJoin(client)));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			cache.clear();
			seed = null;
			lastLevel = null;
		}));
	}

	// ==========================================================================================
	// Server betreten
	// ==========================================================================================

	private void onJoin(Minecraft mc) {
		cache.clear();
		seed = null;
		seedFromSingleplayer = false;

		if (mc.getSingleplayerServer() != null) {
			// Einzelspieler: Seed kennen wir automatisch
			seed = mc.getSingleplayerServer().overworld().getSeed();
			seedFromSingleplayer = true;
		} else {
			seed = config.getSeed(serverKey(mc));
		}

		if (seed == null) {
			chat(prefix().append(Component.literal("Kein Seed fuer diesen Server gespeichert. Eingeben mit ")
					.withStyle(ChatFormatting.GRAY))
					.append(Component.literal("/erzfinder seed <seed>").withStyle(ChatFormatting.YELLOW)));
		} else {
			chat(prefix().append(Component.literal("Seed geladen: " + seed + (seedFromSingleplayer ? " (Einzelspieler)" : ""))
					.withStyle(ChatFormatting.GRAY)));
		}
	}

	private static String serverKey(Minecraft mc) {
		ServerData data = mc.getCurrentServer();
		if (data == null) {
			return "unbekannt";
		}
		return data.ip.trim().toLowerCase(Locale.ROOT);
	}

	// ==========================================================================================
	// Jeder Tick: Chunks nachrechnen + Anzeige
	// ==========================================================================================

	private void onTick(Minecraft mc) {
		ClientLevel level = mc.level;
		LocalPlayer player = mc.player;
		if (level == null || player == null) {
			return;
		}
		if (level != lastLevel) {
			// Dimension gewechselt oder neue Welt
			cache.clear();
			lastLevel = level;
		}
		tickCounter++;
		if (!active) {
			return;
		}

		OreRegistry reg = registry;
		if (seed == null || reg == null) {
			return;
		}
		OreRegistry.DimensionData dim = reg.forDimension(level.dimension());
		if (dim == null) {
			if (config.hud && tickCounter % 20 == 0) {
				overlay(mc, Component.literal("Erzfinder: In dieser Dimension gibt es keine Erze").withStyle(ChatFormatting.GRAY));
			}
			return;
		}

		simulateNearby(level, player, dim);

		if (tickCounter % 100 == 0) {
			pruneFarChunks(player);
		}
		if (config.hud && tickCounter % 5 == 0) {
			updateOverlay(mc, level, player);
		}
	}

	private void simulateNearby(ClientLevel level, LocalPlayer player, OreRegistry.DimensionData dim) {
		if (spiralRadius != config.radius) {
			spiral = buildSpiral(config.radius);
			spiralRadius = config.radius;
		}
		int pcx = Mth.floor(player.getX()) >> 4;
		int pcz = Mth.floor(player.getZ()) >> 4;
		long start = System.nanoTime();

		for (int[] offset : spiral) {
			int cx = pcx + offset[0];
			int cz = pcz + offset[1];
			long key = chunkKey(cx, cz);
			if (cache.containsKey(key) || !neighborsLoaded(level, cx, cz)) {
				continue;
			}
			try {
				cache.put(key, simulator.simulateChunk(level, seed, dim, cx, cz));
			} catch (RuntimeException e) {
				cache.put(key, List.of());
				if (!errorLogged) {
					errorLogged = true;
					LOGGER.error("[Erzfinder] Fehler beim Berechnen von Chunk {} {}", cx, cz, e);
				}
			}
			if (System.nanoTime() - start > TIME_BUDGET_NANOS) {
				break;
			}
		}
	}

	private static boolean neighborsLoaded(ClientLevel level, int cx, int cz) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (!level.hasChunk(cx + dx, cz + dz)) {
					return false;
				}
			}
		}
		return true;
	}

	private void pruneFarChunks(LocalPlayer player) {
		int pcx = Mth.floor(player.getX()) >> 4;
		int pcz = Mth.floor(player.getZ()) >> 4;
		int limit = config.radius + 3;
		Iterator<Long> it = cache.keySet().iterator();
		while (it.hasNext()) {
			long key = it.next();
			int cx = (int) (key >> 32);
			int cz = (int) key;
			if (Math.abs(cx - pcx) > limit || Math.abs(cz - pcz) > limit) {
				it.remove();
			}
		}
	}

	private static long chunkKey(int x, int z) {
		return ((long) x << 32) | (z & 0xFFFFFFFFL);
	}

	private static int[][] buildSpiral(int radius) {
		List<int[]> list = new ArrayList<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				list.add(new int[]{dx, dz});
			}
		}
		list.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
		return list.toArray(new int[0][]);
	}

	// ==========================================================================================
	// Suchen der naechsten Erze (mit Pruefung, ob sie noch da sind)
	// ==========================================================================================

	private List<Found> findNearest(ClientLevel level, LocalPlayer player, int limit) {
		double px = player.getX();
		double py = player.getEyeY();
		double pz = player.getZ();
		List<Found> found = new ArrayList<>();

		for (List<OreSimulator.Vein> veins : cache.values()) {
			for (OreSimulator.Vein vein : veins) {
				if (!config.wanted.contains(vein.type())) {
					continue;
				}
				BlockPos best = null;
				double bestDist = Double.MAX_VALUE;
				int remaining = 0;
				boolean anyVisible = false;
				for (BlockPos pos : vein.blocks()) {
					OreSimulator.Status status = OreSimulator.status(level, pos, vein.type(), vein.config());
					if (status == OreSimulator.Status.WEG) {
						continue; // abgebaut oder nicht da
					}
					if (config.onlyVisible && status != OreSimulator.Status.SICHTBAR) {
						continue;
					}
					remaining++;
					anyVisible |= status == OreSimulator.Status.SICHTBAR;
					double dx = pos.getX() + 0.5 - px;
					double dy = pos.getY() + 0.5 - py;
					double dz = pos.getZ() + 0.5 - pz;
					double dist = dx * dx + dy * dy + dz * dz;
					if (dist < bestDist) {
						bestDist = dist;
						best = pos;
					}
				}
				if (best != null) {
					found.add(new Found(vein, best, Math.sqrt(bestDist),
							anyVisible ? OreSimulator.Status.SICHTBAR : OreSimulator.Status.VERDECKT, remaining));
				}
			}
		}
		found.sort(Comparator.comparingDouble(Found::distance));
		return found.size() > limit ? found.subList(0, limit) : found;
	}

	private void updateOverlay(Minecraft mc, ClientLevel level, LocalPlayer player) {
		if (config.wanted.isEmpty()) {
			return;
		}
		List<Found> nearest = findNearest(level, player, 1);
		if (nearest.isEmpty()) {
			overlay(mc, Component.literal("Erzfinder: nichts in der Naehe gefunden (Radius " + config.radius + " Chunks)")
					.withStyle(ChatFormatting.GRAY));
			return;
		}
		overlay(mc, describe(nearest.get(0), player, false));
	}

	private MutableComponent describe(Found f, LocalPlayer player, boolean withBlockCount) {
		BlockPos p = f.nearest();
		int dy = p.getY() - Mth.floor(player.getY());
		String height = dy > 0 ? "▲" + dy : dy < 0 ? "▼" + (-dy) : "=";
		boolean visible = f.status() == OreSimulator.Status.SICHTBAR;

		MutableComponent text = Component.literal("◆ " + f.vein().type().displayName + " ")
				.withStyle(f.vein().type().color);
		text.append(Component.literal(visible ? "✔ " : "? ")
				.withStyle(visible ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		if (withBlockCount) {
			text.append(Component.literal(f.remaining() + " Bl. ").withStyle(ChatFormatting.GRAY));
		}
		text.append(Component.literal(String.format(Locale.ROOT, "%d m %s %s ",
				Math.round(f.distance()), arrow(player, p), height)).withStyle(ChatFormatting.WHITE));
		text.append(Component.literal("[" + p.getX() + " " + p.getY() + " " + p.getZ() + "]")
				.withStyle(ChatFormatting.DARK_GRAY));
		return text;
	}

	private static String arrow(LocalPlayer player, BlockPos target) {
		double dx = target.getX() + 0.5 - player.getX();
		double dz = target.getZ() + 0.5 - player.getZ();
		if (dx * dx + dz * dz < 1.0) {
			return "●";
		}
		double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
		double relative = Mth.wrapDegrees(targetYaw - player.getYRot());
		int index = Math.floorMod(Math.round(relative / 45.0), 8);
		return ARROWS[index];
	}

	// ==========================================================================================
	// Befehle
	// ==========================================================================================

	private void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(literal("erzfinder")
				.executes(this::help)
				.then(literal("seed")
						.executes(this::showSeed)
						.then(argument("seed", StringArgumentType.greedyString()).executes(this::setSeed)))
				.then(literal("erz")
						.executes(this::listOreTypes)
						.then(argument("art", StringArgumentType.word())
								.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
										Arrays.stream(OreType.values()).map(t -> t.id), builder))
								.executes(this::toggleOre)))
				.then(literal("liste")
						.executes(ctx -> list(ctx, 10))
						.then(argument("anzahl", IntegerArgumentType.integer(1, 50))
								.executes(ctx -> list(ctx, IntegerArgumentType.getInteger(ctx, "anzahl")))))
				.then(literal("hud").executes(this::toggleHud))
				.then(literal("modus").executes(this::toggleMode))
				.then(literal("radius")
						.then(argument("chunks", IntegerArgumentType.integer(1, 32)).executes(this::setRadius)))
				.then(literal("neu").executes(this::reset))
				.then(literal("status").executes(this::status)));
	}

	private int help(CommandContext<FabricClientCommandSource> ctx) {
		send(ctx, Component.literal("Erzfinder – Befehle:").withStyle(ChatFormatting.GOLD));
		send(ctx, line("/erzfinder seed <seed>", "Seed fuer diesen Server eingeben"));
		send(ctx, line("/erzfinder liste [anzahl]", "die naechsten Erz-Adern auflisten"));
		send(ctx, line("/erzfinder erz <art>", "Erz-Art an/aus (z. B. diamant, gold, schutt)"));
		send(ctx, line("/erzfinder hud", "Anzeige ueber der Hotbar an/aus"));
		send(ctx, line("/erzfinder modus", "alle / nur sichtbar bestaetigte Erze"));
		send(ctx, line("/erzfinder radius <chunks>", "Suchradius (Standard 8)"));
		send(ctx, line("/erzfinder neu", "alles neu berechnen"));
		send(ctx, line("/erzfinder status", "Infos anzeigen"));
		send(ctx, Component.literal("✔ = im Spiel als Erz sichtbar, ? = laut Seed da, aber verdeckt (noch nicht abgebaut)")
				.withStyle(ChatFormatting.GRAY));
		return 1;
	}

	private static MutableComponent line(String command, String description) {
		return Component.literal(command).withStyle(ChatFormatting.YELLOW)
				.append(Component.literal(" – " + description).withStyle(ChatFormatting.GRAY));
	}

	private int showSeed(CommandContext<FabricClientCommandSource> ctx) {
		if (seed == null) {
			send(ctx, prefix().append(Component.literal("Noch kein Seed gesetzt.").withStyle(ChatFormatting.RED)));
		} else {
			send(ctx, prefix().append(Component.literal("Seed: " + seed).withStyle(ChatFormatting.WHITE)));
		}
		return 1;
	}

	private int setSeed(CommandContext<FabricClientCommandSource> ctx) {
		String input = StringArgumentType.getString(ctx, "seed").trim();
		if (input.isEmpty()) {
			send(ctx, prefix().append(Component.literal("Bitte einen Seed angeben.").withStyle(ChatFormatting.RED)));
			return 0;
		}
		long parsed;
		try {
			parsed = Long.parseLong(input);
		} catch (NumberFormatException e) {
			parsed = input.hashCode(); // genau wie Minecraft bei Text-Seeds
		}
		seed = parsed;
		seedFromSingleplayer = false;
		Minecraft mc = Minecraft.getInstance();
		if (mc.getSingleplayerServer() == null) {
			config.setSeed(serverKey(mc), parsed);
		}
		cache.clear();
		send(ctx, prefix().append(Component.literal("Seed gesetzt: " + parsed + " – berechne Erze ...")
				.withStyle(ChatFormatting.GREEN)));
		return 1;
	}

	private int listOreTypes(CommandContext<FabricClientCommandSource> ctx) {
		MutableComponent text = prefix().append(Component.literal("Erz-Arten: ").withStyle(ChatFormatting.GRAY));
		for (OreType type : OreType.values()) {
			boolean on = config.wanted.contains(type);
			text.append(Component.literal(type.id + (on ? " ✔" : " ✘") + "  ")
					.withStyle(on ? type.color : ChatFormatting.DARK_GRAY));
		}
		send(ctx, text);
		return 1;
	}

	private int toggleOre(CommandContext<FabricClientCommandSource> ctx) {
		OreType type = OreType.byId(StringArgumentType.getString(ctx, "art"));
		if (type == null) {
			send(ctx, prefix().append(Component.literal("Unbekannte Erz-Art.").withStyle(ChatFormatting.RED)));
			return listOreTypes(ctx);
		}
		boolean nowOn = !config.wanted.remove(type);
		if (nowOn) {
			config.wanted.add(type);
		}
		config.save();
		send(ctx, prefix().append(Component.literal(type.displayName + (nowOn ? " wird angezeigt" : " wird nicht mehr angezeigt"))
				.withStyle(type.color)));
		return 1;
	}

	private int list(CommandContext<FabricClientCommandSource> ctx, int count) {
		Minecraft mc = Minecraft.getInstance();
		if (!checkReady(ctx, mc)) {
			return 0;
		}
		List<Found> nearest = findNearest(mc.level, mc.player, count);
		if (nearest.isEmpty()) {
			send(ctx, prefix().append(Component.literal("Keine passenden Erze in " + config.radius
					+ " Chunks Umkreis gefunden (oder alle schon abgebaut).").withStyle(ChatFormatting.GRAY)));
			return 1;
		}
		send(ctx, prefix().append(Component.literal("Die naechsten " + nearest.size() + " Erz-Adern:")
				.withStyle(ChatFormatting.GOLD)));
		int i = 1;
		for (Found f : nearest) {
			send(ctx, Component.literal(i++ + ". ").withStyle(ChatFormatting.GRAY).append(describe(f, mc.player, true)));
		}
		return 1;
	}

	private int toggleHud(CommandContext<FabricClientCommandSource> ctx) {
		config.hud = !config.hud;
		config.save();
		if (!config.hud) {
			overlay(Minecraft.getInstance(), Component.empty());
		}
		send(ctx, prefix().append(Component.literal("Anzeige " + (config.hud ? "an" : "aus")).withStyle(ChatFormatting.WHITE)));
		return 1;
	}

	private int toggleMode(CommandContext<FabricClientCommandSource> ctx) {
		config.onlyVisible = !config.onlyVisible;
		config.save();
		send(ctx, prefix().append(Component.literal(config.onlyVisible
				? "Modus: nur sichtbar bestaetigte Erze (✔)"
				: "Modus: alle noch vorhandenen Erze (✔ und ?)").withStyle(ChatFormatting.WHITE)));
		return 1;
	}

	private int setRadius(CommandContext<FabricClientCommandSource> ctx) {
		config.radius = IntegerArgumentType.getInteger(ctx, "chunks");
		config.save();
		send(ctx, prefix().append(Component.literal("Radius: " + config.radius + " Chunks").withStyle(ChatFormatting.WHITE)));
		return 1;
	}

	private int reset(CommandContext<FabricClientCommandSource> ctx) {
		cache.clear();
		send(ctx, prefix().append(Component.literal("Alles wird neu berechnet.").withStyle(ChatFormatting.WHITE)));
		return 1;
	}

	private int status(CommandContext<FabricClientCommandSource> ctx) {
		int veins = 0;
		for (List<OreSimulator.Vein> list : cache.values()) {
			veins += list.size();
		}
		send(ctx, prefix().append(Component.literal("Status").withStyle(ChatFormatting.GOLD)));
		send(ctx, Component.literal("Seed: " + (seed == null ? "–" : seed + (seedFromSingleplayer ? " (Einzelspieler)" : "")))
				.withStyle(ChatFormatting.GRAY));
		send(ctx, Component.literal("Erz-Daten geladen: " + (registry != null ? "ja" : "noch nicht"))
				.withStyle(ChatFormatting.GRAY));
		send(ctx, Component.literal("Berechnete Chunks: " + cache.size() + ", Erz-Adern: " + veins)
				.withStyle(ChatFormatting.GRAY));
		send(ctx, Component.literal("Radius: " + config.radius + " Chunks, Modus: "
				+ (config.onlyVisible ? "nur sichtbar" : "alle")).withStyle(ChatFormatting.GRAY));
		return 1;
	}

	private boolean checkReady(CommandContext<FabricClientCommandSource> ctx, Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return false;
		}
		if (seed == null) {
			send(ctx, prefix().append(Component.literal("Erst einen Seed eingeben: /erzfinder seed <seed>")
					.withStyle(ChatFormatting.RED)));
			return false;
		}
		if (registry == null) {
			send(ctx, prefix().append(Component.literal("Erz-Daten werden noch geladen – kurz warten.")
					.withStyle(ChatFormatting.YELLOW)));
			return false;
		}
		if (registry.forDimension(mc.level.dimension()) == null) {
			send(ctx, prefix().append(Component.literal("In dieser Dimension gibt es keine Erze.")
					.withStyle(ChatFormatting.GRAY)));
			return false;
		}
		return true;
	}

	// ==========================================================================================
	// Kleine Helfer fuer Texte
	// ==========================================================================================

	private static MutableComponent prefix() {
		return Component.literal("[Erzfinder] ").withStyle(ChatFormatting.GOLD);
	}

	private static void send(CommandContext<FabricClientCommandSource> ctx, Component text) {
		ctx.getSource().sendFeedback(text);
	}

	private static void chat(Component text) {
		Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(text);
	}

	private static void overlay(Minecraft mc, Component text) {
		mc.gui.hud.setOverlayMessage(text, false);
	}
}
