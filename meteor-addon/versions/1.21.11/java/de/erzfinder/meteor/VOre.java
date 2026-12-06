package de.erzfinder.meteor;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;

import java.util.ArrayList;
import java.util.List;

/** Erz-Daten auslesen (Minecraft 1.21.11). */
public final class VOre {
	private VOre() {
	}

	/** null = keine Erz-Generierung. */
	public static OreCfg ore(PlacedFeature placed) {
		ConfiguredFeature<?, ?> configured = placed.feature().value();
		boolean normal = configured.feature() == Feature.ORE;
		boolean scattered = configured.feature() == Feature.SCATTERED_ORE;
		if (!normal && !scattered) return null;
		if (!(configured.config() instanceof OreConfiguration c)) return null;
		List<OreCfg.Target> targets = new ArrayList<>();
		for (OreConfiguration.TargetBlockState t : c.targetStates) targets.add(new OreCfg.Target(t.target, t.state));
		return new OreCfg(targets, c.size, c.discardChanceOnAirExposure, scattered);
	}

	public static boolean test(RuleTest t, BlockState state, BlockPos pos, RandomSource random) {
		return t.test(state, random);
	}

	/** Alle Vanilla-Weltgenerierungsdaten. */
	public static net.minecraft.core.HolderLookup.Provider lookup() {
		return net.minecraft.data.registries.VanillaRegistries.createLookup();
	}
}
