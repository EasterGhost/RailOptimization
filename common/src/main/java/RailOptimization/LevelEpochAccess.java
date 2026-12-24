package RailOptimization;

import net.minecraft.world.level.Level;

public interface LevelEpochAccess {
	long railoptimization$getBlockChangeEpoch();

	void railoptimization$advanceBlockChangeEpoch();

	static long get(Level level) {
		return ((LevelEpochAccess) level).railoptimization$getBlockChangeEpoch();
	}
}
