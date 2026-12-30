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
	@WrapMethod(method = "hasNeighborSignal")
	private static boolean railoptimization$checkChunk(Level level, BlockPos pos, LevelChunk chunk, BlockPos.MutableBlockPos scratch, Operation<Boolean> original) {
		if (chunk != level.getChunkAt(pos)) throw new AssertionError("Wrong notification chunk at " + pos);
		return original.call(level, pos, chunk, scratch);
	}

	@WrapMethod(method = "notificationSignal")
	private static @Nullable Boolean railoptimization$traceSignal(Level level, BlockPos pos, Operation<@Nullable Boolean> original) {
		Boolean signal = original.call(level, pos);
		NeighborSignalTestCases.recordQuery(pos, signal != null);
		return signal;
	}
}
