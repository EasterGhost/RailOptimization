package RailOptimization;

import RailOptimization.config.RailOptimizationConfigManager;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.redstone.Orientation;

public final class RailNeighborPolicy {
	public static final int SKIP_NC = 1;
	public static final int SKIP_PP = 2;
	public static final int NO_OUTPUT = 4;
	static final int NO_CONDUCTION = 8;
	private static final int WATER_TICK_ONLY = 16;
	private static int appliedMask;
	private static final MethodType NC = MethodType.methodType(void.class, BlockState.class, Level.class, BlockPos.class,
			Block.class, Orientation.class, boolean.class);
	private static final MethodType PP = MethodType.methodType(BlockState.class,
			BlockState.class, LevelReader.class, ScheduledTickAccess.class, BlockPos.class, Direction.class, BlockPos.class,
			BlockState.class, RandomSource.class);
	private static final MethodType SIGNAL = MethodType.methodType(int.class, BlockState.class, BlockGetter.class, BlockPos.class, Direction.class);
	private static final MethodType OWN_SIGNAL = SIGNAL.dropParameterTypes(3, 4);
	private static final ClassValue<Byte> FLAGS = new ClassValue<>() {
		@Override
		protected Byte computeValue(Class<?> type) {
			try {
				var lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
				int flags = owner(lookup, "neighborChanged", NC) == BlockBehaviour.class ? SKIP_NC : 0;
				Class<?> pp = owner(lookup, "updateShape", PP);
				if (pp == BlockBehaviour.class)
					flags |= SKIP_PP;
				else if (pp == BaseRailBlock.class || pp == SlabBlock.class || pp == TrapDoorBlock.class
						|| pp == ChainBlock.class || pp == WaterloggedTransparentBlock.class || pp == EnderChestBlock.class)
					flags |= WATER_TICK_ONLY;
				if (owner(lookup, "getSignal", SIGNAL) == BlockBehaviour.class && owner(lookup, "ownSignal", OWN_SIGNAL) == BlockBehaviour.class
						&& owner(lookup, "getDirectSignal", SIGNAL) == BlockBehaviour.class)
					flags |= NO_OUTPUT;
				return (byte) flags;
			} catch (ReflectiveOperationException | IllegalArgumentException | SecurityException unavailable) {
				return 0;
			}
		}
	};

	private RailNeighborPolicy() {
	}

	private static Class<?> owner(MethodHandles.Lookup lookup, String name, MethodType signature) throws ReflectiveOperationException {
		var callback = lookup.findVirtual(lookup.lookupClass(), name, signature);
		return lookup.revealDirect(callback).getDeclaringClass();
	}

	static void applySettings() {
		var config = RailOptimizationConfigManager.current();
		int mask = NO_OUTPUT | NO_CONDUCTION | (config.skipNC() ? SKIP_NC : 0) | (config.skipPP() ? SKIP_PP : 0);
		if (mask == appliedMask)
			return;
		for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
			Block block = entry.getValue();
			int policy = FLAGS.get(block.getClass());
			boolean fixed = !block.hasDynamicShape() && Identifier.DEFAULT_NAMESPACE.equals(entry.getKey().identifier().getNamespace());
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				int flags = policy;
				if (fixed && !state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
					flags |= NO_CONDUCTION;
				if ((policy & WATER_TICK_ONLY) != 0 && !state.getValueOrElse(BlockStateProperties.WATERLOGGED, true))
					flags |= SKIP_PP;
				((RailStateAccess) (Object) state).railoptimization$setNeighborFlags((byte) (flags & mask));
			}
		}
		appliedMask = mask;
	}
}
