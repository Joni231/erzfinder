package de.erzfinder.meteor;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Rechnet fuer einen Chunk nach, wo Minecraft beim Erzeugen der Welt Erze platziert hat.
 * Der Code folgt Schritt fuer Schritt Minecrafts eigener Erz-Generierung (OreFeature / ScatteredOreFeature),
 * damit der Zufallsgenerator genau die gleichen Zahlen liefert.
 */
public final class OreSimulator {

	/** Wie es um ein berechnetes Erz gerade steht. */
	public enum Status {
		/** Der Block ist im Spiel sichtbar ein Erz dieser Art – bestaetigt. */
		SICHTBAR,
		/** Laut Seed ist hier Erz, der Server zeigt aber Stein (z. B. Anti-Xray) – noch nicht abgebaut. */
		VERDECKT,
		/** Hier ist Luft, Wasser oder ein anderer Block – schon abgebaut oder nicht vorhanden. */
		WEG
	}

	/** Eine Erz-Ader: alle Bloecke, die bei einer Platzierung entstanden sind. */
	public record Vein(OreType type, OreConfiguration config, List<BlockPos> blocks) {}

	private static final RandomSource DUMMY = RandomSource.create(0L);

	private final OreRegistry registry;

	public OreSimulator(OreRegistry registry) {
		this.registry = registry;
	}

	// ------------------------------------------------------------------------------------------
	// Pruefen: Gibt es das Erz noch?
	// ------------------------------------------------------------------------------------------

	public static Status status(ClientLevel level, BlockPos pos, OreType type, OreConfiguration config) {
		if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
			return Status.WEG; // nicht geladen -> koennen wir nicht pruefen
		}
		BlockState state = level.getBlockState(pos);
		if (type.is(state)) {
			return Status.SICHTBAR;
		}
		for (OreConfiguration.TargetBlockState target : config.targetStates) {
			if (target.target.test(state, DUMMY)) {
				return Status.VERDECKT; // noch Stein/Tiefenschiefer/Netherrack – unberuehrt
			}
		}
		return Status.WEG;
	}

	// ------------------------------------------------------------------------------------------
	// Nachrechnen eines Chunks
	// ------------------------------------------------------------------------------------------

	/**
	 * Berechnet alle Erz-Adern eines Chunks. Voraussetzung: der Chunk und seine 8 Nachbarn sind geladen.
	 */
	public List<Vein> simulateChunk(ClientLevel level, long seed, OreRegistry.DimensionData dim, int chunkX, int chunkZ) {
		List<Vein> veins = new ArrayList<>();

		// 1) Welche Biome gibt es im Chunk und drumherum? (genau wie Minecraft: 3x3 Chunks)
		Set<Holder<Biome>> biomeHolders = new HashSet<>();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				LevelChunk chunk = level.getChunk(chunkX + dx, chunkZ + dz);
				for (LevelChunkSection section : chunk.getSections()) {
					section.getBiomes().getAll(biomeHolders::add);
				}
			}
		}
		List<BiomeGenerationSettings> settings = new ArrayList<>();
		for (Holder<Biome> biome : biomeHolders) {
			BiomeGenerationSettings s = registry.settingsFor(biome);
			if (s != null && !settings.contains(s)) {
				settings.add(s);
			}
		}

		// 2) Zufallsgenerator genau so einstellen wie Minecraft
		int minX = chunkX << 4;
		int minZ = chunkZ << 4;
		WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(0L));
		long decorationSeed = random.setDecorationSeed(seed, minX, minZ);
		BlockPos origin = new BlockPos(minX, level.getMinY(), minZ);

		// 3) Jede Erz-Generierung nachspielen
		for (OreRegistry.OreFeature feature : dim.features()) {
			boolean presentInChunk = false;
			for (BiomeGenerationSettings s : settings) {
				if (s.hasFeature(feature.placed())) {
					presentInChunk = true;
					break;
				}
			}
			if (!presentInChunk) {
				continue;
			}
			random.setFeatureSeed(decorationSeed, feature.index(), feature.step());
			Context ctx = new Context(level, random, feature, veins);
			walk(feature.steps(), 0, origin, ctx);
		}
		return veins;
	}

	private record Context(ClientLevel level, RandomSource random, OreRegistry.OreFeature feature, List<Vein> out) {}

	/**
	 * Geht die Platzierungs-Schritte der Reihe nach durch – in genau der Reihenfolge,
	 * in der Minecraft die Zufallszahlen verbraucht.
	 */
	private void walk(List<OreRegistry.Step> steps, int i, BlockPos pos, Context ctx) {
		if (i == steps.size()) {
			placeVein(ctx, pos);
			return;
		}
		RandomSource random = ctx.random();
		switch (steps.get(i)) {
			case OreRegistry.CountStep count -> {
				int n = count.count().sample(random);
				for (int k = 0; k < n; k++) {
					walk(steps, i + 1, pos, ctx);
				}
			}
			case OreRegistry.RarityStep rarity -> {
				if (random.nextFloat() < 1.0F / (float) rarity.chance()) {
					walk(steps, i + 1, pos, ctx);
				}
			}
			case OreRegistry.SquareStep square -> {
				int x = random.nextInt(16) + pos.getX();
				int z = random.nextInt(16) + pos.getZ();
				walk(steps, i + 1, new BlockPos(x, pos.getY(), z), ctx);
			}
			case OreRegistry.HeightStep height -> walk(steps, i + 1, pos.atY(height.sample(random)), ctx);
			case OreRegistry.BiomeStep biome -> {
				BiomeGenerationSettings s = registry.settingsFor(ctx.level().getBiome(pos));
				if (s != null && s.hasFeature(ctx.feature().placed())) {
					walk(steps, i + 1, pos, ctx);
				}
			}
		}
	}

	private void placeVein(Context ctx, BlockPos origin) {
		List<BlockPos> blocks = ctx.feature().scattered()
				? placeScattered(ctx, origin)
				: placeNormal(ctx, origin);
		if (!blocks.isEmpty()) {
			ctx.out().add(new Vein(ctx.feature().type(), ctx.feature().config(), blocks));
		}
	}

	/** Nachbau von Minecrafts OreFeature (normale Erz-Adern). */
	private List<BlockPos> placeNormal(Context ctx, BlockPos origin) {
		RandomSource random = ctx.random();
		OreConfiguration config = ctx.feature().config();
		ClientLevel level = ctx.level();

		float angle = random.nextFloat() * (float) Math.PI;
		float spread = (float) config.size / 8.0F;
		int extra = Mth.ceil(((float) config.size / 16.0F * 2.0F + 1.0F) / 2.0F);
		double x1 = (double) origin.getX() + Math.sin(angle) * (double) spread;
		double x2 = (double) origin.getX() - Math.sin(angle) * (double) spread;
		double z1 = (double) origin.getZ() + Math.cos(angle) * (double) spread;
		double z2 = (double) origin.getZ() - Math.cos(angle) * (double) spread;
		double y1 = (double) (origin.getY() + random.nextInt(3) - 2);
		double y2 = (double) (origin.getY() + random.nextInt(3) - 2);
		int startX = origin.getX() - Mth.ceil(spread) - extra;
		int startY = origin.getY() - 2 - extra;
		int startZ = origin.getZ() - Mth.ceil(spread) - extra;
		int width = 2 * (Mth.ceil(spread) + extra);
		int height = 2 * (2 + extra);

		// (Minecraft prueft hier noch die Gelaendehoehe – Erze liegen praktisch immer darunter.)
		return doPlace(level, random, config, x1, x2, z1, z2, y1, y2, startX, startY, startZ, width, height);
	}

	private List<BlockPos> doPlace(ClientLevel level, RandomSource random, OreConfiguration config,
								   double minX, double maxX, double minZ, double maxZ, double minY, double maxY,
								   int x, int y, int z, int width, int height) {
		List<BlockPos> placed = new ArrayList<>();
		BitSet visited = new BitSet(width * height * width);
		int size = config.size;
		double[] blobs = new double[size * 4];

		for (int k = 0; k < size; k++) {
			float f = (float) k / (float) size;
			double bx = Mth.lerp((double) f, minX, maxX);
			double by = Mth.lerp((double) f, minY, maxY);
			double bz = Mth.lerp((double) f, minZ, maxZ);
			double r = random.nextDouble() * (double) size / 16.0;
			double radius = ((double) (Mth.sin((float) Math.PI * f) + 1.0F) * r + 1.0) / 2.0;
			blobs[k * 4] = bx;
			blobs[k * 4 + 1] = by;
			blobs[k * 4 + 2] = bz;
			blobs[k * 4 + 3] = radius;
		}

		for (int k = 0; k < size - 1; k++) {
			if (!(blobs[k * 4 + 3] <= 0.0)) {
				for (int m = k + 1; m < size; m++) {
					if (!(blobs[m * 4 + 3] <= 0.0)) {
						double dx = blobs[k * 4] - blobs[m * 4];
						double dy = blobs[k * 4 + 1] - blobs[m * 4 + 1];
						double dz = blobs[k * 4 + 2] - blobs[m * 4 + 2];
						double dr = blobs[k * 4 + 3] - blobs[m * 4 + 3];
						if (dr * dr > dx * dx + dy * dy + dz * dz) {
							if (dr > 0.0) {
								blobs[m * 4 + 3] = -1.0;
							} else {
								blobs[k * 4 + 3] = -1.0;
							}
						}
					}
				}
			}
		}

		int levelMin = level.getMinY();
		int levelMaxExclusive = levelMin + level.getHeight();
		BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();

		for (int k = 0; k < size; k++) {
			double radius = blobs[k * 4 + 3];
			if (radius < 0.0) {
				continue;
			}
			double cx = blobs[k * 4];
			double cy = blobs[k * 4 + 1];
			double cz = blobs[k * 4 + 2];
			int fromX = Math.max(Mth.floor(cx - radius), x);
			int fromY = Math.max(Mth.floor(cy - radius), y);
			int fromZ = Math.max(Mth.floor(cz - radius), z);
			int toX = Math.max(Mth.floor(cx + radius), fromX);
			int toY = Math.max(Mth.floor(cy + radius), fromY);
			int toZ = Math.max(Mth.floor(cz + radius), fromZ);

			for (int px = fromX; px <= toX; px++) {
				double ux = ((double) px + 0.5 - cx) / radius;
				if (!(ux * ux < 1.0)) continue;
				for (int py = fromY; py <= toY; py++) {
					double uy = ((double) py + 0.5 - cy) / radius;
					if (!(ux * ux + uy * uy < 1.0)) continue;
					for (int pz = fromZ; pz <= toZ; pz++) {
						double uz = ((double) pz + 0.5 - cz) / radius;
						if (!(ux * ux + uy * uy + uz * uz < 1.0)) continue;
						if (py < levelMin || py >= levelMaxExclusive) continue;
						int bit = px - x + (py - y) * width + (pz - z) * width * height;
						if (visited.get(bit)) continue;
						visited.set(bit);
						mutable.set(px, py, pz);
						if (wouldPlace(level, random, config, mutable)) {
							placed.add(mutable.immutable());
						}
					}
				}
			}
		}
		return placed;
	}

	/** Nachbau von Minecrafts ScatteredOreFeature (verstreute Erze, z. B. Antiker Schutt). */
	private List<BlockPos> placeScattered(Context ctx, BlockPos origin) {
		RandomSource random = ctx.random();
		OreConfiguration config = ctx.feature().config();
		ClientLevel level = ctx.level();
		List<BlockPos> placed = new ArrayList<>();
		int count = random.nextInt(config.size + 1);
		BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
		for (int j = 0; j < count; j++) {
			int magnitude = Math.min(j, 7);
			int ox = Math.round((random.nextFloat() - random.nextFloat()) * (float) magnitude);
			int oy = Math.round((random.nextFloat() - random.nextFloat()) * (float) magnitude);
			int oz = Math.round((random.nextFloat() - random.nextFloat()) * (float) magnitude);
			mutable.set(origin.getX() + ox, origin.getY() + oy, origin.getZ() + oz);
			if (wouldPlace(level, random, config, mutable)) {
				placed.add(mutable.immutable());
			}
		}
		return placed;
	}

	/**
	 * Haette Minecraft hier ein Erz gesetzt? Wir schauen uns dafuer die echte Welt an:
	 * – Ist dort jetzt ein Erz dieser Art, wurde es offensichtlich gesetzt.
	 * – Ist dort noch der passende Stein, pruefen wir die Luft-Regel wie Minecraft.
	 * Dabei werden die Zufallszahlen genau wie im Original verbraucht.
	 */
	private static boolean wouldPlace(ClientLevel level, RandomSource random, OreConfiguration config, BlockPos.MutableBlockPos pos) {
		BlockState current = level.getBlockState(pos);
		for (OreConfiguration.TargetBlockState target : config.targetStates) {
			if (current.is(target.state.getBlock())) {
				shouldSkipAirCheck(random, config.discardChanceOnAirExposure);
				return true;
			}
			if (target.target.test(current, random)) {
				if (shouldSkipAirCheck(random, config.discardChanceOnAirExposure)) {
					return true;
				}
				if (!isNextToAir(level, pos)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean shouldSkipAirCheck(RandomSource random, float chance) {
		if (chance <= 0.0F) {
			return true;
		}
		if (chance >= 1.0F) {
			return false;
		}
		return random.nextFloat() >= chance;
	}

	private static boolean isNextToAir(ClientLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			neighbor.setWithOffset(pos, direction);
			if (level.getBlockState(neighbor).isAir()) {
				return true;
			}
		}
		return false;
	}
}
