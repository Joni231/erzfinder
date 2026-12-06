package de.erzfinder.meteor;

import net.minecraft.ChatFormatting;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

import java.util.Set;

/**
 * Die Erz-Arten, die der Erzfinder kennt.
 * Jede Art gehoert zu einem oder mehreren Bloecken (z. B. normales + Tiefenschiefer-Erz).
 */
public enum OreType {
	DIAMANT("diamant", "Diamant", ChatFormatting.AQUA, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
	SMARAGD("smaragd", "Smaragd", ChatFormatting.GREEN, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE),
	GOLD("gold", "Gold", ChatFormatting.GOLD, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
	EISEN("eisen", "Eisen", ChatFormatting.GRAY, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
	KUPFER("kupfer", "Kupfer", ChatFormatting.RED, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
	KOHLE("kohle", "Kohle", ChatFormatting.DARK_GRAY, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
	REDSTONE("redstone", "Redstone", ChatFormatting.DARK_RED, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
	LAPIS("lapis", "Lapis", ChatFormatting.BLUE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
	ANTIKER_SCHUTT("schutt", "Antiker Schutt", ChatFormatting.LIGHT_PURPLE, Blocks.ANCIENT_DEBRIS),
	QUARZ("quarz", "Netherquarz", ChatFormatting.WHITE, Blocks.NETHER_QUARTZ_ORE),
	NETHERGOLD("nethergold", "Nethergold", ChatFormatting.YELLOW, Blocks.NETHER_GOLD_ORE);

	public final String id;
	public final String displayName;
	public final ChatFormatting color;
	private final Set<Block> blocks;

	OreType(String id, String displayName, ChatFormatting color, Block... blocks) {
		this.id = id;
		this.displayName = displayName;
		this.color = color;
		this.blocks = Set.of(blocks);
	}

	/** Ist dieser Block ein Erz dieser Art? */
	public boolean is(BlockState state) {
		return blocks.contains(state.getBlock());
	}

	/** Welche Erz-Art erzeugt diese Erz-Generierung? (null = keine, die uns interessiert) */
	public static OreType of(OreConfiguration config) {
		for (OreConfiguration.TargetBlockState target : config.targetStates) {
			Block block = target.state.getBlock();
			for (OreType type : values()) {
				if (type.blocks.contains(block)) {
					return type;
				}
			}
		}
		return null;
	}

	public static OreType byId(String id) {
		for (OreType type : values()) {
			if (type.id.equalsIgnoreCase(id)) {
				return type;
			}
		}
		return null;
	}
}
