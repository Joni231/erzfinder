package de.erzfinder.meteor;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;

import java.util.ArrayList;
import java.util.List;

/** Erz-Daten auslesen (Minecraft 26.3: Erz-Features sind eigene Klassen). */
public final class VOre {
	private VOre() {
	}

	/** null = keine Erz-Generierung. */
	public static OreCfg ore(PlacedFeature placed) {
		Feature f = placed.feature().value();
		if (!(f instanceof AbstractOreFeature ore)) return null;
		List<OreCfg.Target> targets = new ArrayList<>();
		for (BlockReplacement r : ore.targetStates()) targets.add(new OreCfg.Target(r.target(), r.state()));
		return new OreCfg(targets, ore.size(), ore.discardChanceOnAirExposure(), f instanceof ScatteredOreFeature);
	}

	public static boolean test(RuleTest t, BlockState state, BlockPos pos, RandomSource random) {
		return t.test(state, pos, random);
	}

	/** Alle Vanilla-Weltgenerierungsdaten. */
	public static net.minecraft.core.HolderLookup.Provider lookup() {
		return net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
	}
}
