package de.erzfinder.meteor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Update-Pruefer: fragt beim Start bei GitHub nach einer neueren Version fuer die eigene
 * Minecraft-Version. Im Hauptmenue erscheint dann eine Frage "Jetzt aktualisieren?".
 * Die neue Datei wird neben die alte gelegt und ersetzt sie beim Beenden von Minecraft.
 */
public final class Updater {
	private static final String MOD_ID = "erzfinder-meteor";
	private static final String REPO = "Joni231/erzfinder";
	private static final String NAME = "Erzfinder (Meteor)";

	private enum State { IDLE, CHECKING, FOUND, ASKED, DOWNLOADING, DONE, NONE }

	private static volatile State state = State.IDLE;
	private static String current = "";
	private static String mc = "";
	private static String newVersion = "";
	private static String downloadUrl = "";
	private static String assetName = "";
	private static Path oldJar;

	private Updater() {
	}

	/** Jeden Client-Tick aufrufen (auch im Hauptmenue). */
	public static void tick() {
		try {
			switch (state) {
				case IDLE -> start();
				case FOUND -> {
					Screen s = V.screen();
					if (s instanceof TitleScreen) ask(s);
				}
				default -> {
				}
			}
		} catch (Throwable t) {
			state = State.NONE;
		}
	}

	private static void start() {
		state = State.NONE;
		Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(MOD_ID);
		if (mod.isEmpty() || FabricLoader.getInstance().isDevelopmentEnvironment()) return;
		String full = mod.get().getMetadata().getVersion().getFriendlyString(); // z. B. 4.4.0+mc26.2
		int i = full.indexOf("+mc");
		if (i < 0) return;
		current = full.substring(0, i);
		mc = full.substring(i + 3);
		List<Path> paths = mod.get().getOrigin().getPaths();
		if (paths.isEmpty() || !paths.get(0).toString().endsWith(".jar")) return;
		oldJar = paths.get(0);
		state = State.CHECKING;
		Thread t = new Thread(Updater::check, NAME + "-Update-Pruefer");
		t.setDaemon(true);
		t.start();
	}

	private static HttpClient http() {
		return HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();
	}

	private static void check() {
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + REPO + "/releases?per_page=50"))
				.header("Accept", "application/vnd.github+json").header("User-Agent", MOD_ID + "-updater")
				.timeout(Duration.ofSeconds(15)).build();
			HttpResponse<String> res = http().send(req, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) {
				state = State.NONE;
				return;
			}
			JsonArray releases = JsonParser.parseString(res.body()).getAsJsonArray();
			String bestVer = null, bestUrl = null, bestName = null;
			for (JsonElement e : releases) {
				JsonObject r = e.getAsJsonObject();
				if (r.has("draft") && r.get("draft").getAsBoolean()) continue;
				String tag = r.get("tag_name").getAsString(); // v4.5.0-mc26.2
				if (!tag.startsWith("v") || !tag.endsWith("-mc" + mc)) continue;
				String ver = tag.substring(1, tag.length() - ("-mc" + mc).length());
				if (newer(ver, current) <= 0) continue;
				if (bestVer != null && newer(ver, bestVer) <= 0) continue;
				String want = MOD_ID + "-" + ver + "+mc" + mc + ".jar";
				for (JsonElement a : r.getAsJsonArray("assets")) {
					JsonObject ao = a.getAsJsonObject();
					if (ao.get("name").getAsString().equals(want)) {
						bestVer = ver;
						bestUrl = ao.get("browser_download_url").getAsString();
						bestName = want;
					}
				}
			}
			if (bestVer == null) {
				state = State.NONE;
				return;
			}
			newVersion = bestVer;
			downloadUrl = bestUrl;
			assetName = bestName;
			state = State.FOUND;
		} catch (Throwable t) {
			state = State.NONE;
		}
	}

	/** Vergleicht Versionen wie 4.10.0 und 4.9.2: >0 wenn a neuer ist. */
	static int newer(String a, String b) {
		String[] x = a.split("\\."), y = b.split("\\.");
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
			if (p != q) return Integer.compare(p, q);
		}
		return 0;
	}

	private static int num(String s) {
		try {
			return Integer.parseInt(s.replaceAll("[^0-9].*$", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static void ask(Screen back) {
		state = State.ASKED;
		V.setScreen(new ConfirmScreen(yes -> {
			if (yes) download(back);
			else V.setScreen(back);
		},
			Component.literal("Update für " + NAME + " verfügbar"),
			Component.literal("Version " + current + " → " + newVersion + " (Minecraft " + mc + "). Jetzt herunterladen? Das Update ist nach dem nächsten Neustart von Minecraft aktiv."),
			Component.literal("Aktualisieren"), Component.literal("Später")));
	}

	private static void download(Screen back) {
		state = State.DOWNLOADING;
		V.setScreen(back);
		Thread t = new Thread(() -> {
			try {
				Path dir = oldJar.getParent();
				Path tmp = dir.resolve(assetName + ".update");
				HttpRequest req = HttpRequest.newBuilder(URI.create(downloadUrl)).header("User-Agent", MOD_ID + "-updater").timeout(Duration.ofMinutes(2)).build();
				HttpResponse<InputStream> res = http().send(req, HttpResponse.BodyHandlers.ofInputStream());
				if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode());
				try (InputStream in = res.body()) {
					Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
				}
				if (Files.size(tmp) < 1000) throw new IllegalStateException("Datei zu klein");
				Path target = dir.resolve(assetName);
				Runtime.getRuntime().addShutdownHook(new Thread(() -> swap(tmp, target)));
				state = State.DONE;
				Minecraft.getInstance().execute(() -> V.setScreen(new ConfirmScreen(quit -> {
					if (quit) Minecraft.getInstance().stop();
					else V.setScreen(back);
				},
					Component.literal(NAME + " " + newVersion + " ist heruntergeladen"),
					Component.literal("Das Update wird aktiv, sobald du Minecraft beendest und neu startest."),
					Component.literal("Minecraft jetzt beenden"), Component.literal("Später"))));
			} catch (Throwable e) {
				state = State.NONE;
				Minecraft.getInstance().execute(() -> V.systemChat(Component.literal("§c[" + NAME + "] Update konnte nicht geladen werden: " + e.getMessage())));
			}
		}, NAME + "-Update-Download");
		t.setDaemon(true);
		t.start();
	}

	/** Beim Beenden: alte Datei weg, neue an ihren Platz. Unter Windows ist die alte noch gesperrt -> kleiner Helfer, der kurz wartet. */
	private static void swap(Path tmp, Path target) {
		try {
			if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
				String cmd = "ping -n 4 127.0.0.1 >nul & del /f /q \"" + oldJar + "\" & move /y \"" + tmp + "\" \"" + target + "\"";
				new ProcessBuilder("cmd", "/c", cmd).start();
			} else {
				Files.deleteIfExists(oldJar);
				Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Throwable ignored) {
		}
	}
}
