package RailOptimization;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.redstone.NeighborUpdater;

public interface RailPaletteAccess<T> {
	Direction[] SHAPE_ORDER = { Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH, Direction.DOWN, Direction.UP };
	int[] SHAPE_ROW_DELTA = rowDeltas(SHAPE_ORDER);
	int[] SHAPE_SHIFT_DELTA = shiftDeltas(SHAPE_ORDER);
	int[] SHAPE_CELL_DELTA = cellDeltas(SHAPE_ORDER);
	int[] UPDATE_ROW_DELTA = rowDeltas(NeighborUpdater.UPDATE_ORDER);
	int[] UPDATE_SHIFT_DELTA = shiftDeltas(NeighborUpdater.UPDATE_ORDER);
	int[] UPDATE_CELL_DELTA = cellDeltas(NeighborUpdater.UPDATE_ORDER);

	private static int[] rowDeltas(Direction[] directions) {
		int[] deltas = new int[directions.length];
		for (int i = 0; i < directions.length; ++i) {
			deltas[i] = (directions[i].getStepY() << 4) + directions[i].getStepZ();
		}
		return deltas;
	}

	private static int[] shiftDeltas(Direction[] directions) {
		int[] deltas = new int[directions.length];
		for (int i = 0; i < directions.length; ++i) {
			deltas[i] = directions[i].getStepX() << 2;
		}
		return deltas;
	}

	static int[] cellDeltas(Direction[] directions) {
		int[] deltas = new int[directions.length];
		for (int i = 0; i < directions.length; ++i) {
			deltas[i] = (directions[i].getStepY() << 8) + (directions[i].getStepZ() << 4) + directions[i].getStepX();
		}
		return deltas;
	}

	static BlockState getBlock(LevelChunk chunk, int x, int y, int z) {
		LevelChunkSection[] sections = chunk.getSections();
		int index = chunk.getSectionIndex(y);
		if (index < 0 || index >= sections.length) return Blocks.AIR.defaultBlockState();
		LevelChunkSection section = sections[index];
		return section.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : getBlock(section, x, y, z);
	}

	@SuppressWarnings("unchecked")
	static BlockState getBlock(LevelChunkSection section, int x, int y, int z) {
		return ((RailPaletteAccess<BlockState>) (Object) section.getStates()).railoptimization$getBlock(x, y, z);
	}

	@SuppressWarnings("unchecked")
	static int scanShape(LevelChunkSection section, int lx, int ly, int lz, int index, RailNotificationBatch batch) {
		return ((RailPaletteAccess<BlockState>) (Object) section.getStates()).railoptimization$scanShape(lx, ly, lz, index, batch);
	}

	@SuppressWarnings("unchecked")
	static int scanNeighbor(LevelChunkSection section, int lx, int ly, int lz, int mask, RailNotificationBatch batch) {
		return ((RailPaletteAccess<BlockState>) (Object) section.getStates()).railoptimization$scanNeighbor(lx, ly, lz, mask, batch);
	}

	T railoptimization$getBlock(int x, int y, int z);

	int railoptimization$scanSignal(int cell, int[] offsets, int start, int mask);

	int railoptimization$scanShape(int lx, int ly, int lz, int index, RailNotificationBatch batch);

	int railoptimization$scanNeighbor(int lx, int ly, int lz, int mask, RailNotificationBatch batch);

	void railoptimization$setBatch(long[] positions, T[] targets, int[] next, int first, int[] paletteIds);
}
