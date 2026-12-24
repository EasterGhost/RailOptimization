package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;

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
			boolean eastWest = RailPath.RAIL_AXIS[RailPath.railData(state) & RailStateAccess.SHAPE_MASK] == RailPath.AXIS_EAST_WEST;
			int dx = eastWest ? -1 : 0;
			int dz = eastWest ? 0 : 1;
			powerBranch(self, level, pos, state, context, dx, dz, true, remaining);
			split = context.changeList.size();
			powerBranch(self, level, pos, state, context, -dx, -dz, false, remaining);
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
			int stepX, int stepZ, boolean forward, int remaining) {
		MutableBlockPos cursor = context.railCursor;
		cursor.set(pos);
		int direction = forward ? 0 : 1;
		int step = ((RailPath.railData(sourceState) & RailStateAccess.SHAPE_MASK) << 1) | direction;
		RailShape flatShape = stepX != 0 ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
		for (int i = 0; i < context.railPowerLimit; ++i) {
			int previousY = cursor.getY();
			int x = cursor.getX() + stepX;
			int z = cursor.getZ() + stepZ;
			int rise = RailPath.STEP_Y[step];
			int y = previousY + rise;
			BlockState rail = context.worldState(level, cursor.set(x, y, z));
			if (!RailPath.isSameRailWithAxis(self, rail, flatShape)) {
				if (rise != 0) break;
				rail = context.worldState(level, cursor.set(x, y - 1, z));
				if (!RailPath.isSameRailWithAxis(self, rail, flatShape)) break;
			}
			if (RailPath.isPowered(rail)) break;

			int shape = RailPath.railData(rail) & RailStateAccess.SHAPE_MASK;
			if (remaining > 0 && RailPath.connectsBackTo(shape, forward, cursor.getY(), previousY)) {
				--remaining;
			} else {
				remaining = context.hasNeighborSignal(level, cursor) ? context.railPowerLimit : supply(self, level, cursor, rail, context);
				if (remaining < 0) break;
			}

			context.changeList.queue(cursor, rail, true);
			step = (shape << 1) | direction;
		}
	}
}
