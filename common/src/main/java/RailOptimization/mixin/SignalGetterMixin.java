package RailOptimization.mixin;

import RailOptimization.RailNeighborSignalChecker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.SignalGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SignalGetter.class, priority = 900)
public interface SignalGetterMixin {
	@Inject(method = "hasNeighborSignal", at = @At("HEAD"), cancellable = true)
	private void railoptimization$checkSignal(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (!(this instanceof ServerLevel level)) return;
		Boolean signal = RailNeighborSignalChecker.notificationSignal(level, pos);
		if (signal != null) cir.setReturnValue(signal);
	}
}
