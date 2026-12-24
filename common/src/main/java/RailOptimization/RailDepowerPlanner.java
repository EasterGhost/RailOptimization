package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.LevelChunk;

final class RailDepowerPlanner {
	private static final int SUPPLIED = -1;

	private RailDepowerPlanner() {
	}

	static int plan(PoweredRailBlock self, Level level, BlockPos pos, BlockState state, RailUpdateContext context) {
		int limit = context.railPowerLimit;
		int first = scan(self, level, pos, state, true, context, 0, 0, limit);
		if (first == SUPPLIED) return SUPPLIED;
		long firstChecks = context.pendingConnectionChecks;
		int second = scan(self, level, pos, state, false, context, limit, 0, limit);
		if (second == SUPPLIED) return SUPPLIED;
		long secondChecks = context.pendingConnectionChecks;

		context.changeList.queue(pos, state, false);
		collect(self, level, pos, state, true, context, 0, first, firstChecks);
		int split = context.changeList.size();
		collect(self, level, pos, state, false, context, limit, second, secondChecks);
		return split;
	}

	private static void collect(PoweredRailBlock self, Level level, BlockPos pos, BlockState state, boolean forward,
			RailUpdateContext context, int offset, int count, long checks) {
		int limit = context.railPowerLimit;
		if (count == limit)
			count = scan(self, level, pos, state, forward, context, offset, limit, limit * 2);

		MutableBlockPos cursor = context.railCursor;
		int previousY = pos.getY();
		BlockState previous = state;
		for (int i = 0; i < count; ++i) {
			int index = offset + i;
			long position = context.pathPositions[index];
			BlockState rail = context.pathStates[index];
			cursor.set(BlockPos.getX(position), BlockPos.getY(position), BlockPos.getZ(position));
			if ((checks & (1L << i)) != 0 && !RailPath.connectsBackTo(self, level, cursor, rail, forward, previousY, previous, context)
					&& RailSignalSearcher.remainingPower(self, level, cursor, rail, !forward, context) >= 0)
				break;
			context.changeList.queue(cursor, rail, false);
			previousY = cursor.getY();
			previous = rail;
		}
	}

	@SuppressWarnings("null")
	private static int scan(PoweredRailBlock self, Level level, BlockPos origin, BlockState sourceState, boolean forward, RailUpdateContext context,
			int offset, int start, int end) {
		MutableBlockPos cursor = context.railCursor;
		BlockState previousState;
		if (start == 0) {
			cursor.set(origin);
			previousState = sourceState;
		} else {
			long position = context.pathPositions[offset + start - 1];
			cursor.set(BlockPos.getX(position), BlockPos.getY(position), BlockPos.getZ(position));
			previousState = context.pathStates[offset + start - 1];
		}
		int previousShape = RailPath.railData(previousState) & RailStateAccess.SHAPE_MASK;
		int initialStep = (previousShape << 1) | (forward ? 0 : 1);
		Direction travel = RailPath.STEP_X[initialStep] != 0
				? (forward ? Direction.WEST : Direction.EAST) : (forward ? Direction.SOUTH : Direction.NORTH);
		int poweredLength = start;
		int limit = context.railPowerLimit;
		long connectionChecks = 0;
		LevelChunk chunk = context.getChunk(level, cursor);
		int chunkX = cursor.getX() >> 4;
		int chunkZ = cursor.getZ() >> 4;
		walk: for (int index = start + 1; index <= end; ++index) {
			int previousY = cursor.getY();
			int step = (previousShape << 1) | (forward ? 0 : 1);
			int x = cursor.getX() + RailPath.STEP_X[step];
			int y = cursor.getY() + RailPath.STEP_Y[step];
			int z = cursor.getZ() + RailPath.STEP_Z[step];
			RailShape axisShape = RailPath.STEP_FLAT[step];
			boolean checkBelow = RailPath.STEP_BELOW[step] != 0;
			int nextChunkX = x >> 4;
			int nextChunkZ = z >> 4;
			BlockState state;
			boolean primary = true;
			while (true) {
				context.scratchPos.set(x, y, z);
				if (nextChunkX == chunkX && nextChunkZ == chunkZ) {
					state = chunk.getBlockState(context.scratchPos);
				} else if (!level.isInValidBounds(context.scratchPos)) {
					state = level.getBlockState(context.scratchPos);
				} else {
					chunk = context.getChunk(level, context.scratchPos);
					chunkX = nextChunkX;
					chunkZ = nextChunkZ;
					state = chunk.getBlockState(context.scratchPos);
				}
				if (RailPath.isSameRailWithAxis(self, state, axisShape))
					break;
				if (!primary || !checkBelow)
					break walk;
				primary = false;
				--y;
			}
			if (!RailPath.isPowered(state)) {
				break;
			}

			cursor.set(x, y, z);
			boolean skipPrevious = y == previousY && (previousState.getBlock() == Blocks.POWERED_RAIL || previousState.getBlock() == Blocks.ACTIVATOR_RAIL);
			if (RailNeighborSignalChecker.hasNeighborSignalFast(level, cursor, context.scratchPos, chunk, chunkX, chunkZ, skipPrevious ? travel : null)) {
				return index <= limit ? SUPPLIED : index - limit - 1;
			}
			int shape = RailPath.railData(state) & RailStateAccess.SHAPE_MASK;
			if (index <= limit) {
				int reverseStep = (shape << 1) | (forward ? 1 : 0);
				if (y + RailPath.STEP_Y[reverseStep] != previousY)
					connectionChecks |= 1L << (index - 1);
				context.pathStates[offset + index - 1] = state;
				context.pathPositions[offset + index - 1] = cursor.asLong();
			}
			poweredLength = index;
			previousState = state;
			previousShape = shape;
		}
		context.pendingConnectionChecks = connectionChecks;
		return Math.min(limit, poweredLength);
	}
}
