package RailOptimization.mixin;

import RailOptimization.LevelEpochAccess;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Level.class)
public abstract class LevelMixin implements LevelEpochAccess {
	@Unique
	private long railoptimization$blockChangeEpoch;

	@Override
	public long railoptimization$getBlockChangeEpoch() {
		return railoptimization$blockChangeEpoch;
	}

	@Override
	public void railoptimization$advanceBlockChangeEpoch() {
		++railoptimization$blockChangeEpoch;
	}
}
