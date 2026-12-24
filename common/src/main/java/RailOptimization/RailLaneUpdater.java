package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;

final class RailLaneUpdater {
	private RailLaneUpdater() {
	}

	static void update(PoweredRailBlock self, Level level, BlockPos pos, BlockState state, boolean powered, RailUpdateContext context) {
		boolean direct = context.hasNeighborSignal(level, pos);
		int split;
		if (powered) {
			if (direct) return;
			split = RailDepowerPlanner.plan(self, level, pos, state, context);
			if (split < 0) {
				RailUpdateMemo.confirmUnchanged(level, pos, true, context.railPowerLimit);
				return;
			}
		} else {
			int remaining = direct ? context.railPowerLimit : supply(self, level, pos, state, context);
			if (remaining < 0) {
				RailUpdateMemo.confirmUnchanged(level, pos, false, context.railPowerLimit);
				return;
			}
			context.changeList.queue(pos, state, true);
			powerBranch(self, level, pos, state, context, true, remaining);
			split = context.changeList.size();
			powerBranch(self, level, pos, state, context, false, remaining);
		}

		context.memo.beginWalk(level);
		RailUpdateMemo.trackContext(context.memo);
		RailSupportCache.beginLaneWrite();
		try {
			context.batchWriter.write(level, context);
		} finally {
			RailSupportCache.endLaneWrite();
		}
		RailUpdateNotifier.updateRails(level, split, context.changeList, context.scratchPos);
	}

	private static int supply(PoweredRailBlock self, Level level, BlockPos pos, BlockState state, RailUpdateContext context) {
		int remaining = RailSignalSearcher.remainingPower(self, level, pos, state, true, context);
		return remaining >= 0 ? remaining : RailSignalSearcher.remainingPower(self, level, pos, state, false, context);
	}

	private static void powerBranch(PoweredRailBlock self, Level level, BlockPos pos, BlockState sourceState, RailUpdateContext context,
			boolean forward, int remaining) {
		MutableBlockPos cursor = context.railCursor;
		cursor.set(pos);
		BlockState previous = sourceState;
		for (int i = 0; i < context.railPowerLimit; ++i) {
			int previousY = cursor.getY();
			BlockState rail = RailPath.findNextRailState(self, level, cursor, previous, forward, context);
			if (rail == null || RailPath.isPowered(rail)) break;

			if (remaining > 0 && ((cursor.getY() == previousY && !RailPath.isAscending(rail))
					|| RailPath.connectsBackTo(self, level, cursor, rail, forward, previousY, previous, context))) {
				--remaining;
			} else {
				remaining = context.hasNeighborSignal(level, cursor) ? context.railPowerLimit : supply(self, level, cursor, rail, context);
				if (remaining < 0) break;
			}

			context.changeList.queue(cursor, rail, true);
			previous = rail;
		}
	}
}
