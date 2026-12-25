package RailOptimization.gametest.mixin;

import RailOptimization.gametest.NeighborSignalTestCases;
import RailOptimization.RailNeighborSignalChecker;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = RailNeighborSignalChecker.class, remap = false)
public abstract class NeighborSignalGameTestMixin {
	@WrapMethod(method = "notificationChunk")
	private static @Nullable LevelChunk railoptimization$traceSignal(Level level, BlockPos pos, Operation<@Nullable LevelChunk> original) {
		LevelChunk chunk = original.call(level, pos);
		if (chunk != null && chunk != level.getChunkAt(pos)) throw new AssertionError("Wrong notification chunk at " + pos);
		NeighborSignalTestCases.recordQuery(pos, chunk != null);
		return chunk;
	}
}
