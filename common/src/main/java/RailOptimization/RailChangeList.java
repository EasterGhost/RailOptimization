package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;

final class RailChangeList {
	private final long[] positions;
	private final BlockState[] states;
	private final BlockState[] targets;
	private final boolean[] ascending;
	private int size;
	private boolean hasSlope;
	private boolean vanillaRails = true;

	RailChangeList(int capacity) {
		this.positions = new long[capacity];
		this.states = new BlockState[capacity];
		this.targets = new BlockState[capacity];
		this.ascending = new boolean[capacity];
	}

	BlockState pendingState(BlockPos pos) {
		if (size == 0) return null;
		long position = pos.asLong();
		for (int index = size - 1; index >= 0; --index) {
			if (positions[index] == position) {
				return targets[index];
			}
		}
		return null;
	}

	void queue(BlockPos pos, BlockState state, boolean powered) {
		queue(pos.asLong(), state, powered);
	}

	void queue(long position, BlockState state, boolean powered) {
		positions[size] = position;
		Block block = state.getBlock();
		vanillaRails &= block == Blocks.POWERED_RAIL || block == Blocks.ACTIVATOR_RAIL;
		states[size] = state;
		targets[size] = state.setValue(PoweredRailBlock.POWERED, powered);
		boolean isAscending = RailPath.isAscending(state);
		ascending[size] = isAscending;
		hasSlope |= isAscending;
		size++;
	}

	void reset() {
		size = 0;
		hasSlope = false;
		vanillaRails = true;
	}

	int size() {
		return size;
	}

	boolean onlyVanillaRails() {
		return vanillaRails;
	}

	boolean isFlatSourceAtFirstEnd(int split) {
		return !hasSlope && split == 1 && size > 1;
	}

	boolean secondBranchFirst(int split, boolean eastWest) {
		if (hasSlope && split > 1 && split < size) {
			int firstY = BlockPos.getY(positions[1]);
			int secondY = BlockPos.getY(positions[split]);
			if (firstY != secondY) return secondY > firstY;
		}
		return !eastWest;
	}

	long[] positions() {
		return positions;
	}

	long position(int index) {
		return positions[index];
	}

	BlockState[] targets() {
		return targets;
	}

	BlockState target(int index) {
		return targets[index];
	}

	BlockState state(int index) {
		return states[index];
	}

	boolean isAscending(int index) {
		return ascending[index];
	}
}
