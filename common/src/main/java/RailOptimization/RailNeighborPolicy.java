package RailOptimization;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;

public final class RailNeighborPolicy {
	private static final MethodType NC = MethodType.methodType(void.class, BlockState.class, Level.class, BlockPos.class,
			Block.class, Orientation.class, boolean.class);
	private static final ClassValue<Boolean> SKIP = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			try {
				// Resolve inherited overrides as well as methods declared on the concrete block.
				var lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
				var callback = lookup.findVirtual(type, "neighborChanged", NC);
				return lookup.revealDirect(callback).getDeclaringClass() == BlockBehaviour.class;
			} catch (ReflectiveOperationException | IllegalArgumentException | SecurityException unavailable) {
				return false;
			}
		}
	};

	private RailNeighborPolicy() {
	}

	public static boolean skip(Block block) {
		return SKIP.get(block.getClass());
	}
}
