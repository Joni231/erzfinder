package de.erzfinder.meteor;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;

import java.util.List;

/** Versionsunabhaengige Kopie einer Erz-Einstellung (welche Steine, wie gross, Luft-Regel). */
public final class OreCfg {
	public final List<Target> targetStates;
	public final int size;
	public final float discardChanceOnAirExposure;
	public final boolean scattered;

	public OreCfg(List<Target> targetStates, int size, float discardChanceOnAirExposure, boolean scattered) {
		this.targetStates = targetStates;
		this.size = size;
		this.discardChanceOnAirExposure = discardChanceOnAirExposure;
		this.scattered = scattered;
	}

	/** Welcher Stein wird durch welches Erz ersetzt. */
	public static final class Target {
		public final RuleTest target;
		public final BlockState state;

		public Target(RuleTest target, BlockState state) {
			this.target = target;
			this.state = state;
		}

		public boolean test(BlockState current, BlockPos pos, RandomSource random) {
			return VOre.test(target, current, pos, random);
		}
	}
}
