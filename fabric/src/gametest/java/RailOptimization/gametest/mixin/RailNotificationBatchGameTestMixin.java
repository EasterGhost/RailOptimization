package RailOptimization.gametest.mixin;

import RailOptimization.RailNotificationBatch;
import RailOptimization.gametest.RailNeighborUpdateTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RailNotificationBatch.class, remap = false)
public abstract class RailNotificationBatchGameTestMixin {
	@Inject(method = "dispatchShape", at = @At("HEAD"))
	private static void railoptimization$traceShape(Level level, BlockState previous, Direction from, BlockPos target, BlockPos origin, BlockState rail, CallbackInfo ci) {
		RailNeighborUpdateTrace.recordShape(level, target);
	}
}
