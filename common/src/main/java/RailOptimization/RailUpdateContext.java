package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

final class RailUpdateContext {
	final RailUpdateMemo memo = new RailUpdateMemo();
	final RailChangeList changeList;
	final RailBatchWriter batchWriter;
	final MutableBlockPos railCursor = new MutableBlockPos();
	final MutableBlockPos scratchPos = new MutableBlockPos();
	final BlockState[] pathStates;
	final long[] pathPositions;
	final int railPowerLimit;
	long pendingConnectionChecks;
	private LevelChunk chunk;
	private int chunkX;
	private int chunkZ;

	RailUpdateContext(int railPowerLimit) {
		this.railPowerLimit = railPowerLimit;
		changeList = new RailChangeList(railPowerLimit * 2 + 1);
		batchWriter = new RailBatchWriter(changeList);
		pathStates = new BlockState[railPowerLimit * 2];
		pathPositions = new long[railPowerLimit * 2];
	}

	void reset() {
		changeList.reset();
		chunk = null;
	}

	boolean hasNeighborSignal(Level level, BlockPos pos) {
		int posChunkX = pos.getX() >> 4;
		int posChunkZ = pos.getZ() >> 4;
		return RailNeighborSignalChecker.hasNeighborSignalFast(level, pos, scratchPos, getChunk(level, posChunkX, posChunkZ), posChunkX, posChunkZ);
	}

	BlockState getBlockState(Level level, BlockPos pos) {
		BlockState pending = changeList.pendingState(pos);
		return pending != null ? pending : worldState(level, pos);
	}

	@SuppressWarnings("null")
	BlockState worldState(Level level, BlockPos pos) {
		if (!level.isInValidBounds(pos)) {
			return level.getBlockState(pos);
		}

		return RailPaletteAccess.getBlock(getChunk(level, pos), pos.getX(), pos.getY(), pos.getZ());
	}

	LevelChunk getChunk(Level level, BlockPos pos) {
		return getChunk(level, pos.getX() >> 4, pos.getZ() >> 4);
	}

	private LevelChunk getChunk(Level level, int nextChunkX, int nextChunkZ) {
		if (chunk == null || nextChunkX != chunkX || nextChunkZ != chunkZ) {
			chunk = level.getChunk(nextChunkX, nextChunkZ);
			chunkX = nextChunkX;
			chunkZ = nextChunkZ;
		}
		return chunk;
	}
}
