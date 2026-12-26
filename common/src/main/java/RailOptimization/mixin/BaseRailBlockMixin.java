package RailOptimization.mixin;

import RailOptimization.RailLogic;
import RailOptimization.RailNeighborBatchAccess;
import RailOptimization.RailNotificationBatch;
import RailOptimization.RailPath;
import RailOptimization.RailSupportCache;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BaseRailBlock.class)
public abstract class BaseRailBlockMixin {
	@Unique
	private boolean railoptimization$useCachedRail() {
		return ((Object) this == Blocks.POWERED_RAIL || (Object) this == Blocks.ACTIVATOR_RAIL) && RailLogic.isOptimizationEnabled();
	}

	@WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState railoptimization$reuseNeighborState(Level level, BlockPos pos, Operation<BlockState> original, BlockState state) {
		RailNotificationBatch batch = ((RailNeighborBatchAccess) level.neighborUpdater).railoptimization$currentBatch();
		if (batch != null && railoptimization$useCachedRail() && batch.consumeNeighbor(pos, state)) return state;
		return original.call(level, pos);
	}

	@WrapOperation(method = {"neighborChanged", "getRailDirection", "getRailShape"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"))
	private Comparable<?> railoptimization$reuseShape(BlockState state, Property<?> property, Operation<Comparable<?>> original) {
		if (railoptimization$useCachedRail()) return RailPath.railShape(state);
		return original.call(state, property);
	}

	@WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/BaseRailBlock;shouldBeRemoved(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/properties/RailShape;)Z"))
	private boolean railoptimization$reuseSupportCheck(BlockPos pos, Level level, RailShape shape, Operation<Boolean> original) {
		if (railoptimization$useCachedRail()) {
			return RailSupportCache.shouldBeRemoved(pos, level, shape);
		}
		return original.call(pos, level, shape);
	}
}
