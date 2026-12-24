package RailOptimization.gametest;

import RailOptimization.RailLogic;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity.AnimationStatus;
import net.minecraft.world.level.block.state.properties.RailShape;

public final class RailShulkerBoxTestCases {
	private RailShulkerBoxTestCases() {
	}

	@SuppressWarnings({"null", "removal"})
	public static void openingBreaksConduction(GameTestHelper helper, Consumer<BlockPos> markVanilla) {
		boolean previous = RailLogic.isOptimizationEnabled();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		var sequence = helper.startSequence();
		for (boolean optimized : new boolean[]{false, true}) {
			BlockPos box = new BlockPos(4, optimized ? 3 : 23, 4);
			BlockPos repeater = box.north();
			BlockPos rail = box.south();
			sequence.thenExecute(() -> {
				RailLogic.setOptimizationEnabled(optimized);
				helper.setBlock(box.below(), Blocks.SMOOTH_STONE);
				helper.setBlock(box, Blocks.SHULKER_BOX.defaultBlockState().setValue(ShulkerBoxBlock.FACING, Direction.UP));
				for (int i = 0; i < 3; i++) {
					BlockPos pos = rail.east(i);
					if (!optimized) markVanilla.accept(helper.absolutePos(pos));
					helper.setBlock(pos.below(), Blocks.SMOOTH_STONE);
					helper.setBlock(pos, Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST));
				}
				helper.setBlock(repeater.below(), Blocks.GLASS);
				helper.setBlock(repeater, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.NORTH));
				helper.setBlock(repeater.north(), Blocks.REDSTONE_BLOCK);
			}).thenExecuteAfter(5, () -> {
				check(helper, box, AnimationStatus.CLOSED);
				BlockPos pos = helper.absolutePos(box.west());
				player.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				helper.useBlock(box, player);
			}).thenExecuteAfter(13, () -> {
				check(helper, box, AnimationStatus.OPENED);
				player.closeContainer();
			}).thenExecuteAfter(13, () -> check(helper, box, AnimationStatus.CLOSED));
		}
		sequence.thenExecute(() -> {
			RailLogic.setOptimizationEnabled(previous);
			helper.getLevel().getServer().getPlayerList().remove(player);
		}).thenSucceed();
	}

	private static void check(GameTestHelper helper, BlockPos box, AnimationStatus expected) {
		boolean conducting = expected == AnimationStatus.CLOSED;
		helper.assertValueEqual(helper.getBlockEntity(box, ShulkerBoxBlockEntity.class).getAnimationStatus(), expected, "shulker lid");
		helper.assertBlockProperty(box.north(), RepeaterBlock.POWERED, true);
		helper.assertValueEqual(helper.getBlockState(box).isRedstoneConductor(helper.getLevel(), helper.absolutePos(box)), conducting, "shulker conduction");
		helper.assertValueEqual(helper.getLevel().hasNeighborSignal(helper.absolutePos(box.south())), conducting, "rail signal");
		for (int i = 0; i < 3; i++)
			helper.assertBlockProperty(box.south().east(i), PoweredRailBlock.POWERED, conducting);
	}
}
