package RailOptimization.gametest;

import RailOptimization.RailLogic;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.RailShape;

public final class RailZeroTickTestCases {
	public enum Layout {
		POWER_BLOCK, ALIGNED, PERPENDICULAR, GAP, RELAY, CUT_FIRST;

		boolean pushesRedstone() {
			return this == POWER_BLOCK || this == CUT_FIRST;
		}

		RailShape incomingShape() {
			return this == PERPENDICULAR ? RailShape.NORTH_SOUTH : RailShape.EAST_WEST;
		}
	}

	private RailZeroTickTestCases() {
	}

	public static void run(GameTestHelper helper, Layout layout, Consumer<BlockPos> markVanilla) {
		boolean previous = RailLogic.isOptimizationEnabled();
		var sequence = helper.startSequence();
		for (boolean optimized : new boolean[]{false, true}) {
			BlockPos push = new BlockPos(12, optimized ? 3 : 23, 6);
			BlockPos cut = push.west();
			BlockPos trigger = push.north().west(4);
			BlockPos lever = (layout == Layout.CUT_FIRST ? trigger.east(7) : trigger).north();
			sequence.thenExecute(() -> {
				RailLogic.setOptimizationEnabled(optimized);
				place(helper, layout, push, trigger, lever, optimized ? pos -> {} : markVanilla);
			}).thenExecuteAfter(4, () -> {
				helper.assertBlockProperty(cut, PistonBaseBlock.EXTENDED, false);
				helper.assertBlockProperty(push, PistonBaseBlock.EXTENDED, false);
				checkOutput(helper, layout, push, false);
				helper.pullLever(lever);
				for (int i = 0; i < 8; i++) helper.assertBlockProperty(trigger.east(i), PoweredRailBlock.POWERED, true);
			}).thenExecuteAfter(1, () -> {
				helper.assertBlockProperty(cut, PistonBaseBlock.EXTENDED, true);
				if (layout == Layout.CUT_FIRST) {
					helper.assertBlockProperty(push, PistonBaseBlock.EXTENDED, false);
				} else {
					var moving = helper.getBlockEntity(push, PistonMovingBlockEntity.class);
					helper.assertTrue(moving.isSourcePiston() && !moving.isExtending(), Component.literal("Expected immediate retraction"));
				}
				checkOutput(helper, layout, push, layout != Layout.CUT_FIRST);
			}).thenExecuteAfter(4, () -> {
				helper.assertBlockPresent(Blocks.STICKY_PISTON, push);
				helper.assertBlockProperty(push, PistonBaseBlock.EXTENDED, false);
				checkOutput(helper, layout, push, layout != Layout.CUT_FIRST);
			});
		}
		sequence.thenExecute(() -> RailLogic.setOptimizationEnabled(previous)).thenSucceed();
	}

	private static void checkOutput(GameTestHelper helper, Layout layout, BlockPos push, boolean moved) {
		BlockPos destination = push.south(2);
		helper.assertBlockPresent(Blocks.AIR, moved ? push.south() : destination);
		if (layout.pushesRedstone()) {
			helper.assertBlockPresent(Blocks.REDSTONE_BLOCK, moved ? destination : push.south());
		} else if (!moved) {
			helper.assertBlockProperty(push.south(), PoweredRailBlock.SHAPE, layout.incomingShape());
			helper.assertBlockProperty(push.south(), PoweredRailBlock.POWERED, false);
		}
		int lastPowered = switch (layout) {
			case GAP -> moved ? 8 : 3;
			case RELAY -> moved ? 14 : 3;
			default -> moved ? 12 : -1;
		};
		BlockPos start = (layout.pushesRedstone() ? destination.south() : destination).west(4);
		for (int i = 0; i < 16; i++) {
			if (!moved && !layout.pushesRedstone() && i == 4) continue;
			BlockPos rail = start.east(i);
			helper.assertBlockPresent(Blocks.POWERED_RAIL, rail);
			helper.assertBlockProperty(rail, PoweredRailBlock.SHAPE, RailShape.EAST_WEST);
			helper.assertBlockProperty(rail, PoweredRailBlock.POWERED, i <= lastPowered);
		}
	}

	private static void place(GameTestHelper helper, Layout layout, BlockPos push, BlockPos trigger, BlockPos lever, Consumer<BlockPos> markVanilla) {
		for (int i = 0; i < 8; i++) rail(helper, trigger.east(i), RailShape.EAST_WEST, markVanilla);
		helper.setBlock(lever.below(), Blocks.GLASS);
		helper.setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
		BlockPos target = push.south(layout.pushesRedstone() ? 3 : 2);
		for (int i = -4; i <= 11; i++) {
			if (i == 0 && !layout.pushesRedstone()) {
				markVanilla.accept(helper.absolutePos(target));
				helper.setBlock(target.below(), Blocks.SMOOTH_STONE);
			} else rail(helper, target.east(i), RailShape.EAST_WEST, markVanilla);
		}
		if (layout.pushesRedstone()) {
			helper.setBlock(push.south(), Blocks.REDSTONE_BLOCK);
		} else {
			rail(helper, push.south(), layout.incomingShape(), markVanilla);
			if (layout == Layout.GAP || layout == Layout.RELAY) {
				helper.setBlock(target.west(5), Blocks.REDSTONE_BLOCK);
				if (layout == Layout.RELAY) helper.getLevel().setBlock(helper.absolutePos(target.east(2).south()),
						Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
			} else helper.setBlock(target.south(), Blocks.REDSTONE_BLOCK);
		}
		helper.setBlock(push.west(), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
		helper.setBlock(push, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.SOUTH));
		helper.setBlock(push.west().above(), Blocks.REDSTONE_BLOCK);
		helper.setBlock(push.west(2).above(), Blocks.REDSTONE_BLOCK);
	}

	private static void rail(GameTestHelper helper, BlockPos pos, RailShape shape, Consumer<BlockPos> markVanilla) {
		markVanilla.accept(helper.absolutePos(pos));
		helper.setBlock(pos.below(), Blocks.SMOOTH_STONE);
		helper.setBlock(pos, Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, shape));
	}
}
