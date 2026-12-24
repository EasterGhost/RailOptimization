package RailOptimization;

import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;

public final class RailPath {
	static final byte AXIS_EAST_WEST = 1;
	static final byte AXIS_NORTH_SOUTH = 2;
	static final RailShape[] RAIL_SHAPES = RailShape.values();
	static final byte[] RAIL_AXIS = new byte[RAIL_SHAPES.length];
	private static final boolean[] RAIL_ASCENDING = new boolean[RAIL_SHAPES.length];
	static final byte[] STEP_Y = new byte[RAIL_SHAPES.length << 1];

	static {
		RAIL_AXIS[RailShape.EAST_WEST.ordinal()] = AXIS_EAST_WEST;
		RAIL_AXIS[RailShape.ASCENDING_EAST.ordinal()] = AXIS_EAST_WEST;
		RAIL_AXIS[RailShape.ASCENDING_WEST.ordinal()] = AXIS_EAST_WEST;
		RAIL_AXIS[RailShape.NORTH_SOUTH.ordinal()] = AXIS_NORTH_SOUTH;
		RAIL_AXIS[RailShape.ASCENDING_NORTH.ordinal()] = AXIS_NORTH_SOUTH;
		RAIL_AXIS[RailShape.ASCENDING_SOUTH.ordinal()] = AXIS_NORTH_SOUTH;

		RAIL_ASCENDING[RailShape.ASCENDING_EAST.ordinal()] = true;
		RAIL_ASCENDING[RailShape.ASCENDING_WEST.ordinal()] = true;
		RAIL_ASCENDING[RailShape.ASCENDING_NORTH.ordinal()] = true;
		RAIL_ASCENDING[RailShape.ASCENDING_SOUTH.ordinal()] = true;

		STEP_Y[RailShape.ASCENDING_WEST.ordinal() << 1] = 1;
		STEP_Y[RailShape.ASCENDING_SOUTH.ordinal() << 1] = 1;
		STEP_Y[(RailShape.ASCENDING_EAST.ordinal() << 1) | 1] = 1;
		STEP_Y[(RailShape.ASCENDING_NORTH.ordinal() << 1) | 1] = 1;
	}

	private RailPath() {
	}

	static boolean isAscending(BlockState state) {
		return RAIL_ASCENDING[railData(state) & RailStateAccess.SHAPE_MASK];
	}

	static boolean isMismatchedRailAxis(RailShape expected, int actual) {
		return RAIL_AXIS[actual] == (expected == RailShape.EAST_WEST ? AXIS_NORTH_SOUTH : AXIS_EAST_WEST);
	}

	static boolean connectsBackTo(int shape, boolean forward, int y, int previousY) {
		int reverseStep = (shape << 1) | (forward ? 1 : 0);
		int rise = STEP_Y[reverseStep];
		int nextY = y + rise;
		return nextY == previousY || (rise == 0 && nextY - 1 == previousY);
	}

	static boolean isSameRailWithAxis(PoweredRailBlock self, BlockState state, RailShape expectedShape) {
		return state.is(self) && !isMismatchedRailAxis(expectedShape, railData(state) & RailStateAccess.SHAPE_MASK);
	}

	public static RailShape railShape(BlockState state) {
		return RAIL_SHAPES[railData(state) & RailStateAccess.SHAPE_MASK];
	}

	static boolean isPowered(BlockState state) {
		return (railData(state) & RailStateAccess.POWERED_MASK) != 0;
	}

	static int railData(BlockState state) {
		return ((RailStateAccess) (Object) state).railoptimization$getRailData();
	}
}
