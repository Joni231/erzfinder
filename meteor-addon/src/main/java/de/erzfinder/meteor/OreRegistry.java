package de.erzfinder.meteor;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.heightproviders.TrapezoidHeight;
import net.minecraft.world.level.levelgen.heightproviders.UniformHeight;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Liest aus den eingebauten Vanilla-Daten von Minecraft, welche Erz-Generierungen es gibt,
 * in welcher Reihenfolge sie laufen (wichtig fuer den Zufallsgenerator) und wie sie platziert werden.
 * So muss nichts von Hand eingetragen werden – die Werte kommen direkt aus Minecraft 26.2.
 */
public final class OreRegistry {

	/** Ein Schritt der Platzierung (so wie Minecraft ihn intern ausfuehrt). */
	public sealed interface Step permits CountStep, RarityStep, SquareStep, HeightStep, BiomeStep {}
	public record CountStep(IntProvider count) implements Step {}
	public record RarityStep(int chance) implements Step {}
	public record SquareStep() implements Step {}
	public record BiomeStep() implements Step {}
	public record HeightStep(boolean trapezoid, int min, int max, int plateau) implements Step {
		public int sample(RandomSource random) {
			if (min > max) {
				return min;
			}
			if (!trapezoid) {
				return Mth.randomBetweenInclusive(random, min, max);
			}
			int range = max - min;
			if (plateau >= range) {
				return Mth.randomBetweenInclusive(random, min, max);
			}
			int half = (range - plateau) / 2;
			int rest = range - half;
			return min + Mth.randomBetweenInclusive(random, 0, rest) + Mth.randomBetweenInclusive(random, 0, half);
		}
	}

	/** Eine einzelne Erz-Generierung (z. B. "kleine Diamant-Adern") mit allem, was zum Nachrechnen noetig ist. */
	public record OreFeature(PlacedFeature placed, OreConfiguration config, boolean scattered,
							 int step, int index, OreType type, List<Step> steps) {}

	/** Alle Erz-Generierungen einer Dimension. */
	public record DimensionData(List<OreFeature> features) {}

	private final HolderLookup.Provider lookup;
	private final HolderLookup.RegistryLookup<Biome> biomes;
	private final Map<ResourceKey<Biome>, Optional<BiomeGenerationSettings>> settingsCache = new HashMap<>();
	private DimensionData overworld;
	private DimensionData nether;

	private OreRegistry(HolderLookup.Provider lookup) {
		this.lookup = lookup;
		this.biomes = lookup.lookupOrThrow(Registries.BIOME);
	}

	/** Dauert ca. 1 Sekunde – deshalb im Hintergrund aufrufen. */
	public static OreRegistry load() {
		OreRegistry registry = new OreRegistry(VanillaRegistries.createLookup());
		registry.overworld = registry.build(MultiNoiseBiomeSourceParameterLists.OVERWORLD, -64, 384);
		registry.nether = registry.build(MultiNoiseBiomeSourceParameterLists.NETHER, 0, 128);
		return registry;
	}

	/** Daten fuer die Dimension, in der der Spieler ist (null im End – dort gibt es keine Erze). */
	public DimensionData forDimension(ResourceKey<Level> dimension) {
		if (dimension == Level.OVERWORLD) {
			return overworld;
		}
		if (dimension == Level.NETHER) {
			return nether;
		}
		return null;
	}

	/** Die Generierungs-Einstellungen eines Bioms (aus den Vanilla-Daten). */
	public BiomeGenerationSettings settingsFor(Holder<Biome> biome) {
		Optional<ResourceKey<Biome>> key = biome.unwrapKey();
		if (key.isEmpty()) {
			return null;
		}
		return settingsCache.computeIfAbsent(key.get(),
				k -> biomes.get(k).map(h -> h.value().getGenerationSettings())).orElse(null);
	}

	private DimensionData build(ResourceKey<MultiNoiseBiomeSourceParameterList> paramsKey, int minY, int genDepth) {
		MultiNoiseBiomeSourceParameterList params = lookup
				.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
				.getOrThrow(paramsKey).value();

		// Gleiche Biom-Reihenfolge wie Minecraft selbst (wichtig fuer die Feature-Nummern!)
		List<Holder<Biome>> possibleBiomes = params.parameters().values().stream()
				.map(Pair::getSecond)
				.distinct()
				.toList();

		List<FeatureSorter.StepFeatureData> perStep = FeatureSorter.buildFeaturesPerStep(
				possibleBiomes,
				(Holder<Biome> biome) -> {
					List<HolderSet<PlacedFeature>> features = biome.value().getGenerationSettings().features();
					return features;
				},
				true);

		List<OreFeature> result = new ArrayList<>();
		for (int step = 0; step < perStep.size(); step++) {
			List<PlacedFeature> features = perStep.get(step).features();
			for (int index = 0; index < features.size(); index++) {
				PlacedFeature placed = features.get(index);
				ConfiguredFeature<?, ?> configured = placed.feature().value();
				boolean normalOre = configured.feature() == Feature.ORE;
				boolean scatteredOre = configured.feature() == Feature.SCATTERED_ORE;
				if (!normalOre && !scatteredOre) {
					continue;
				}
				if (!(configured.config() instanceof OreConfiguration config)) {
					continue;
				}
				OreType type = OreType.of(config);
				if (type == null) {
					continue; // z. B. Erde, Kies, Granit ...
				}
				List<Step> steps = convertPlacement(placed.placement(), minY, genDepth);
				if (steps == null) {
					ErzfinderClient.LOGGER.warn("[Erzfinder] Unbekannte Platzierung bei {} – wird uebersprungen", type.displayName);
					continue;
				}
				result.add(new OreFeature(placed, config, scatteredOre, step, index, type, steps));
			}
		}
		ErzfinderClient.LOGGER.info("[Erzfinder] {} Erz-Generierungen geladen (Hoehe {} bis {})",
				result.size(), minY, minY + genDepth);
		return new DimensionData(List.copyOf(result));
	}

	/** Uebersetzt Minecrafts Platzierungs-Regeln in unsere einfachen Schritte. */
	private static List<Step> convertPlacement(List<PlacementModifier> modifiers, int minY, int genDepth) {
		List<Step> steps = new ArrayList<>();
		try {
			for (PlacementModifier modifier : modifiers) {
				if (modifier instanceof CountPlacement) {
					steps.add(new CountStep((IntProvider) readField(modifier, IntProvider.class)));
				} else if (modifier instanceof RarityFilter) {
					steps.add(new RarityStep((Integer) readField(modifier, int.class)));
				} else if (modifier instanceof InSquarePlacement) {
					steps.add(new SquareStep());
				} else if (modifier instanceof BiomeFilter) {
					steps.add(new BiomeStep());
				} else if (modifier instanceof HeightRangePlacement) {
					HeightProvider height = (HeightProvider) readField(modifier, HeightProvider.class);
					HeightStep heightStep = convertHeight(height, minY, genDepth);
					if (heightStep == null) {
						return null;
					}
					steps.add(heightStep);
				} else {
					return null;
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			ErzfinderClient.LOGGER.error("[Erzfinder] Konnte Platzierung nicht lesen", e);
			return null;
		}
		return steps;
	}

	private static HeightStep convertHeight(HeightProvider height, int minY, int genDepth) throws ReflectiveOperationException {
		boolean trapezoid;
		if (height instanceof UniformHeight) {
			trapezoid = false;
		} else if (height instanceof TrapezoidHeight) {
			trapezoid = true;
		} else {
			return null;
		}
		List<Object> anchors = readFields(height, VerticalAnchor.class);
		if (anchors.size() != 2) {
			return null;
		}
		Integer a = resolve((VerticalAnchor) anchors.get(0), minY, genDepth);
		Integer b = resolve((VerticalAnchor) anchors.get(1), minY, genDepth);
		if (a == null || b == null) {
			return null;
		}
		int plateau = 0;
		if (trapezoid) {
			plateau = (Integer) readField(height, int.class);
		}
		// In den Vanilla-Daten ist "min" immer kleiner als "max" – so ist die Feld-Reihenfolge egal.
		return new HeightStep(trapezoid, Math.min(a, b), Math.max(a, b), plateau);
	}

	private static Integer resolve(VerticalAnchor anchor, int minY, int genDepth) {
		if (anchor instanceof VerticalAnchor.Absolute absolute) {
			return absolute.y();
		}
		if (anchor instanceof VerticalAnchor.AboveBottom aboveBottom) {
			return minY + aboveBottom.offset();
		}
		if (anchor instanceof VerticalAnchor.BelowTop belowTop) {
			return genDepth - 1 + minY - belowTop.offset();
		}
		return null;
	}

	// ---- kleine Helfer, um private Werte aus Minecraft-Klassen zu lesen ----

	private static Object readField(Object target, Class<?> type) throws ReflectiveOperationException {
		List<Object> values = readFields(target, type);
		if (values.isEmpty()) {
			throw new NoSuchFieldException(type.getSimpleName() + " in " + target.getClass().getSimpleName());
		}
		return values.get(0);
	}

	private static List<Object> readFields(Object target, Class<?> type) throws ReflectiveOperationException {
		List<Object> values = new ArrayList<>();
		for (Class<?> c = target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
			for (Field field : c.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}
				if (type.isAssignableFrom(field.getType())) {
					field.setAccessible(true);
					values.add(field.get(target));
				}
			}
		}
		return values;
	}
}
