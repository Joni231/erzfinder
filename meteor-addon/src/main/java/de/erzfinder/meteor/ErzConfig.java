package de.erzfinder.meteor;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Properties;
import java.util.Set;

/** Speichert Einstellungen in .minecraft/config/erzfinder.properties (Seed pro Server). */
public final class ErzConfig {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("erzfinder.properties");
	private final Properties props = new Properties();

	public final Set<OreType> wanted = EnumSet.of(OreType.DIAMANT, OreType.ANTIKER_SCHUTT);
	public boolean hud = true;
	public boolean onlyVisible = false;
	public int radius = 8;

	public void load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
				props.load(reader);
			} catch (IOException e) {
				ErzfinderClient.LOGGER.warn("[Erzfinder] Konnte Einstellungen nicht laden", e);
			}
		}
		hud = Boolean.parseBoolean(props.getProperty("hud", "true"));
		onlyVisible = Boolean.parseBoolean(props.getProperty("nurSichtbar", "false"));
		try {
			radius = Math.max(1, Math.min(32, Integer.parseInt(props.getProperty("radius", "8"))));
		} catch (NumberFormatException ignored) {
			radius = 8;
		}
		String ores = props.getProperty("erze");
		if (ores != null) {
			wanted.clear();
			for (String id : ores.split(",")) {
				OreType type = OreType.byId(id.trim());
				if (type != null) {
					wanted.add(type);
				}
			}
		}
	}

	public void save() {
		props.setProperty("hud", Boolean.toString(hud));
		props.setProperty("nurSichtbar", Boolean.toString(onlyVisible));
		props.setProperty("radius", Integer.toString(radius));
		StringBuilder ores = new StringBuilder();
		for (OreType type : wanted) {
			if (!ores.isEmpty()) ores.append(',');
			ores.append(type.id);
		}
		props.setProperty("erze", ores.toString());
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
				props.store(writer, "Erzfinder Einstellungen");
			}
		} catch (IOException e) {
			ErzfinderClient.LOGGER.warn("[Erzfinder] Konnte Einstellungen nicht speichern", e);
		}
	}

	public Long getSeed(String server) {
		String value = props.getProperty("seed." + server);
		if (value == null) {
			return null;
		}
		try {
			return Long.parseLong(value);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public void setSeed(String server, long seed) {
		props.setProperty("seed." + server, Long.toString(seed));
		save();
	}
}
