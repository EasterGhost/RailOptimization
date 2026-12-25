package RailOptimization.gametest.mixin;

import RailOptimization.gametest.NeighborSignalTestCases;
import RailOptimization.RailNeighborSignalChecker;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = RailNeighborSignalChecker.class, remap = false)
public abstract class NeighborSignalGameTestMixin {
	@WrapMethod(method = "canOptimize")
	private static boolean railoptimization$traceSignal(Level level, BlockPos pos, Operation<Boolean> original) {
		boolean fast = original.call(level, pos);
		NeighborSignalTestCases.recordQuery(pos, fast);
		return fast;
	}
}
