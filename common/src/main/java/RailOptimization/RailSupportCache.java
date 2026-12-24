package RailOptimization;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.jspecify.annotations.Nullable;

public final class RailSupportCache {

	private static final int SUPPORTED = 1;
	private static final int REUSABLE = 3;
	private static final int CAPACITY = 256;
	private static final long HASH_MULTIPLIER = 0x9E3779B97F4A7C15L;
	private static final int HASH_SHIFT = Long.SIZE - Integer.numberOfTrailingZeros(CAPACITY);
	private static final ThreadLocal<Cache> CACHE = ThreadLocal.withInitial(Cache::new);

	private RailSupportCache() {
	}

	public static boolean shouldBeRemoved(BlockPos pos, Level level, RailShape shape) {
		Cache cache = CACHE.get();
		RailNotificationBatch batch = ((RailNeighborBatchAccess) level.neighborUpdater).railoptimization$currentBatch();
		if (batch == null && cache.writeDepth == 0 && (cache.level != level || cache.observedEpoch != cache.epoch.get()))
			refresh(cache, level);
		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();
		if (!supported(cache, batch, level, x, y - 1, z))
			return true;
		return switch (shape) {
			case ASCENDING_EAST -> !supported(cache, batch, level, x + 1, y, z);
			case ASCENDING_WEST -> !supported(cache, batch, level, x - 1, y, z);
			case ASCENDING_NORTH -> !supported(cache, batch, level, x, y, z - 1);
			case ASCENDING_SOUTH -> !supported(cache, batch, level, x, y, z + 1);
			default -> false;
		};
	}

	private static boolean supported(Cache cache, @Nullable RailNotificationBatch batch, Level level, int x, int y, int z) {
		if (batch != null) {
			BlockPos pos = cache.scratchPos.set(x, y, z);
			return batch.neighborState(level, pos).isFaceSturdy(level, pos, Direction.UP, SupportType.RIGID);
		}
		boolean reuse = cache.writeDepth == 0 && cache.level == level;
		long position = BlockPos.asLong(x, y, z);
		int index = (int) ((position * HASH_MULTIPLIER) >>> HASH_SHIFT);
		int generation = cache.generation;
		if (reuse && cache.generations[index] == generation && cache.positions[index] == position)
			return true;
		long epoch = cache.observedEpoch;
		int flags = supportFlags(level, cache.scratchPos.set(x, y, z), reuse);
		if (flags == REUSABLE && cache.level == level && cache.writeDepth == 0 && cache.generation == generation && cache.epoch.get() == epoch) {
			cache.positions[index] = position;
			cache.generations[index] = generation;
		}
		return (flags & SUPPORTED) != 0;
	}

	@SuppressWarnings("null")
	private static int supportFlags(Level level, BlockPos pos, boolean allowReuse) {
		BlockState state = level.getBlockState(pos);
		if (!state.isFaceSturdy(level, pos, Direction.UP, SupportType.RIGID))
			return 0;
		return allowReuse && !state.getBlock().hasDynamicShape() ? REUSABLE : SUPPORTED;
	}

	private static void refresh(Cache cache, Level level) {
		if (cache.level != level) {
			cache.level = level;
			cache.epoch = ((LevelEpochAccess) level).railoptimization$getBlockChangeEpoch();
		}
		cache.observedEpoch = cache.epoch.get();
		cache.invalidate();
	}

	static boolean isWriting() {
		return CACHE.get().writeDepth != 0;
	}

	static void beginLaneWrite() {
		Cache cache = CACHE.get();
		cache.invalidate();
		cache.writeDepth++;
	}

	static void endLaneWrite() {
		CACHE.get().writeDepth--;
	}

	private static final class Cache {
		final MutableBlockPos scratchPos = new MutableBlockPos();
		final long[] positions = new long[CAPACITY];
		final int[] generations = new int[CAPACITY];
		Level level;
		AtomicLong epoch;
		long observedEpoch;
		int generation = 1;
		int writeDepth;

		void invalidate() {
			if (++generation == 0) {
				Arrays.fill(generations, 0);
				generation = 1;
			}
		}
	}
}
