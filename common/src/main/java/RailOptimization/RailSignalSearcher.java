package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;

final class RailSignalSearcher {
	private RailSignalSearcher() {
	}

	static int remainingPower(PoweredRailBlock self, Level level, BlockPos pos, BlockState state, boolean forward, RailUpdateContext context) {
		int shape = RailPath.railData(state) & RailStateAccess.SHAPE_MASK;
		int remaining = context.railPowerLimit;
		byte axis = RailPath.RAIL_AXIS[shape];
		int direction = forward ? 0 : 1;
		int step = (shape << 1) | direction;
		int stepX = axis == RailPath.AXIS_EAST_WEST ? (forward ? -1 : 1) : 0;
		int stepZ = axis == RailPath.AXIS_NORTH_SOUTH ? (forward ? 1 : -1) : 0;
		byte oppositeAxis = axis == RailPath.AXIS_EAST_WEST ? RailPath.AXIS_NORTH_SOUTH : RailPath.AXIS_EAST_WEST;
		int x = pos.getX() + stepX;
		int rise = RailPath.STEP_Y[step];
		int y = pos.getY() + rise;
		int z = pos.getZ() + stepZ;
		boolean checkBelow = rise == 0;
		while (true) {
			context.scratchPos.set(x, y, z);
			BlockState candidate = context.getBlockState(level, context.scratchPos);
			if (!candidate.is(self)) {
				if (!checkBelow) return -1;
				--y;
				checkBelow = false;
				continue;
			}
			int data = RailPath.railData(candidate);
			shape = data & RailStateAccess.SHAPE_MASK;
			byte railAxis = RailPath.RAIL_AXIS[shape];
			if (railAxis == oppositeAxis || (data & RailStateAccess.POWERED_MASK) == 0) return -1;
			--remaining;
			if (context.hasNeighborSignal(level, context.scratchPos)) return remaining;
			if (remaining == 0) return -1;
			step = (shape << 1) | direction;
			x += stepX;
			rise = RailPath.STEP_Y[step];
			y += rise;
			z += stepZ;
			checkBelow = rise == 0;
		}
	}
}
