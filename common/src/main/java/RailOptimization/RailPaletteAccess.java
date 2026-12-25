package RailOptimization;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

public interface RailPaletteAccess<T> {

	@SuppressWarnings("unchecked")
	static BlockState getBlock(LevelChunkSection section, int x, int y, int z) {
		return ((RailPaletteAccess<BlockState>) (Object) section.getStates()).railoptimization$getBlock(x, y, z);
	}

	T railoptimization$getBlock(int x, int y, int z);

	void railoptimization$setBatch(long[] positions, T[] targets, int[] next, int first, int[] paletteIds);
}
