package RailOptimization.mixin;

import RailOptimization.RailNeighborSignalChecker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SignalGetter.class, priority = 900)
public interface SignalGetterMixin {
	@Inject(method = "hasNeighborSignal", at = @At("HEAD"), cancellable = true)
	private void railoptimization$checkSignal(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (!(this instanceof ServerLevel level)) return;
		LevelChunk chunk = RailNeighborSignalChecker.notificationChunk(level, pos);
		if (chunk != null) cir.setReturnValue(RailNeighborSignalChecker.hasNeighborSignal(level, pos, chunk));
	}
}
