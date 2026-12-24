package RailOptimization.gametest.mixin;

import RailOptimization.gametest.batch.RailBatchWriteAudit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
public abstract class RailBatchClientGameTestMixin {
	@Inject(method = "blockChanged", at = @At("RETURN"))
	private void railoptimization$recordClientUpdate(BlockPos pos, CallbackInfo ci) {
		if (RailBatchWriteAudit.enabled) RailBatchWriteAudit.clientUpdates.add(pos.immutable());
	}
}
