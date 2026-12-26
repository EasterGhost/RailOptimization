package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class RailLogic {
	private static volatile int railPowerLimit = 8;
	private static volatile boolean optimizationEnabled = true;
	private static volatile Block lastReusableMemoSource;

	private static final class ContextPool {
		RailUpdateContext context;
		boolean busy;
	}

	private static final ThreadLocal<ContextPool> CONTEXT_POOL = ThreadLocal.withInitial(ContextPool::new);

	private RailLogic() {
	}

	private static RailUpdateContext acquire(ContextPool pool, int limit) {
		if (pool.busy) {
			return new RailUpdateContext(limit);
		}

		pool.busy = true;
		RailUpdateContext context = pool.context;
		if (context == null || context.railPowerLimit != limit) {
			context = new RailUpdateContext(limit);
			pool.context = context;
		}
		return context;
	}

	public static void setRailPowerLimit(int powerLimit) {
		railPowerLimit = powerLimit;
	}

	public static boolean isOptimizationEnabled() {
		return optimizationEnabled;
	}

	public static void setOptimizationEnabled(boolean enabled) {
		optimizationEnabled = enabled;
	}

	public static boolean tryCustomUpdateState(PoweredRailBlock self, BlockState state, Level level, BlockPos pos, Block sourceBlock) {
		if (!optimizationEnabled) {
			return false;
		}
		int limit = railPowerLimit;
		boolean currentlyPowered = RailPath.isPowered(state);
		if (canReuseConfirmedState(self, sourceBlock, level, pos.asLong(), limit, currentlyPowered)) {
			return true;
		}
		ContextPool pool = CONTEXT_POOL.get();
		RailUpdateContext context = acquire(pool, limit);
		try {
			RailLaneUpdater.update(self, level, pos, state, currentlyPowered, context);
		} finally {
			if (context == pool.context) {
				context.reset();
				pool.busy = false;
			}
		}
		return true;
	}

	private static boolean canReuseConfirmedState(PoweredRailBlock self, Block sourceBlock, Level level, long position, int powerLimit,
			boolean currentPowered) {
		if (sourceBlock != self && sourceBlock != lastReusableMemoSource) {
			BlockState sourceState = sourceBlock.defaultBlockState();
			if (sourceState.hasBlockEntity() || sourceState.isSignalSource() || sourceState.hasAnalogOutputSignal()) {
				return false;
			}
			lastReusableMemoSource = sourceBlock;
		}
		return RailUpdateMemo.isConfirmed(level, position, powerLimit, currentPowered);
	}
}
