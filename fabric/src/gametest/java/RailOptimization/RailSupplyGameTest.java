package RailOptimization;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;

public class RailSupplyGameTest {
	@GameTest(environment = "railoptimization-gametest:serial_201", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 20)
	public void bridgingAGapRechecksSupplyAtTheLimit(GameTestHelper helper) {
		BlockState rail = Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST);
		for (boolean relay : new boolean[]{false, true}) {
			BlockPos start = new BlockPos(4, 3, relay ? 12 : 4);
			for (boolean vanilla : new boolean[]{true, false}) {
				BlockPos source = vanilla ? start.above(20) : start;
				for (int i = 0; i <= 15; ++i) {
					BlockPos pos = source.east(i);
					if (vanilla) RailLogicTestAccess.forceVanillaAt(helper.absolutePos(pos));
					helper.setBlock(pos.below(), Blocks.STONE);
					if (i != 4) helper.setBlock(pos, rail);
				}
				helper.setBlock(source.west(), Blocks.REDSTONE_BLOCK);
				if (relay) helper.getLevel().setBlock(helper.absolutePos(source.east(6).south()),
						Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
				helper.assertBlockProperty(source.east(6), PoweredRailBlock.POWERED, false);
				helper.setBlock(source.east(4), rail);
			}
			for (int i = 0; i <= 15; ++i) {
				BlockPos pos = start.east(i);
				helper.assertBlockProperty(pos.above(20), PoweredRailBlock.POWERED, i <= (relay ? 14 : 8));
				helper.assertBlockProperty(pos, PoweredRailBlock.POWERED, helper.getBlockState(pos.above(20)).getValue(PoweredRailBlock.POWERED));
			}
		}
		helper.succeed();
	}

	@GameTest(environment = "railoptimization-gametest:serial_108", maxTicks = 1)
	public void remainingPowerRespectsDirectionAndPendingChanges(GameTestHelper helper) {
		Level level = helper.getLevel();
		BlockPos start = helper.absolutePos(new BlockPos(1, 2, 2));
		BlockPos middle = start.east();
		BlockPos end = middle.east();
		PoweredRailBlock rail = (PoweredRailBlock) Blocks.POWERED_RAIL;
		BlockState off = rail.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST);
		BlockState on = off.setValue(PoweredRailBlock.POWERED, true);
		for (BlockPos pos : new BlockPos[]{start, middle, end}) {
			level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
			level.setBlock(pos, on, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
		}
		level.setBlock(end.south(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);

		RailUpdateContext context = new RailUpdateContext(8);
		helper.assertValueEqual(6, RailSignalSearcher.remainingPower(rail, level, start, off, false, context), "two steps to source");
		helper.assertValueEqual(-1, RailSignalSearcher.remainingPower(rail, level, start, off, true, context), "opposite direction");
		helper.assertValueEqual(0, RailSignalSearcher.remainingPower(rail, level, start, off, false, new RailUpdateContext(2)), "last reachable rail");
		helper.assertValueEqual(-1, RailSignalSearcher.remainingPower(rail, level, start, off, false, new RailUpdateContext(1)), "out of range");

		context.changeList.queue(middle, on, false);
		helper.assertValueEqual(-1, RailSignalSearcher.remainingPower(rail, level, start, on, false, context), "pending removal breaks supply");
		context.reset();
		helper.assertValueEqual(6, RailSignalSearcher.remainingPower(rail, level, start, on, false, context), "reset restores the world view");
		helper.succeed();
	}
}
