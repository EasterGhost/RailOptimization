package RailOptimization.gametest;

import RailOptimization.RailNeighborSignalChecker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.jspecify.annotations.Nullable;

public final class NeighborSignalTestCases {
	private static @Nullable BlockPos watched;
	private static int optimized;
	private static int vanilla;

	public static void recordQuery(BlockPos pos, boolean fast) {
		if (!pos.equals(watched)) return;
		if (fast) optimized++;
		else vanilla++;
	}

	private NeighborSignalTestCases() {
	}

	public static boolean vanillaSignal(Level level, BlockPos pos) {
		for (Direction direction : Direction.values()) {
			if (level.getSignal(pos.relative(direction), direction) > 0) return true;
		}
		return false;
	}

	@SuppressWarnings("null")
	public static void devicesMatchVanilla(GameTestHelper helper) {
		devicesMatchVanilla(helper, false);
	}

	@SuppressWarnings("null")
	public static void devicesMatchVanilla(GameTestHelper helper, boolean trace) {
		Level level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO);
		for (int local : new int[] { 8, 15 }) {
			BlockPos lever = new BlockPos(4 + Math.floorMod(local - origin.getX() - 4, 16), 3,
					4 + Math.floorMod(local - origin.getZ() - 4, 16));
			helper.setBlock(lever.below(), Blocks.SMOOTH_STONE);
			helper.setBlock(lever, Blocks.LEVER.defaultBlockState()
					.setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR)
					.setValue(LeverBlock.FACING, Direction.NORTH));
			helper.setBlock(lever.east(), Blocks.HOPPER);
			helper.setBlock(lever.south().below(), Blocks.COPPER_BULB.waxed().unaffected());
			BlockPos center = helper.absolutePos(lever);
			helper.assertValueEqual(RailNeighborSignalChecker.notificationSignal(level, center) == null, true, "no rail notification");
			BlockPos.MutableBlockPos scratchPos = new BlockPos.MutableBlockPos();
			for (int step = 0; step <= 4; step++) {
				if (step != 0) helper.pullLever(lever);
				boolean powered = (step & 1) != 0;
				helper.assertBlockProperty(lever.east(), HopperBlock.ENABLED, !powered);
				helper.assertBlockProperty(lever.south().below(), CopperBulbBlock.POWERED, powered);
				helper.assertBlockProperty(lever.south().below(), CopperBulbBlock.LIT, step == 1 || step == 2);
				helper.assertValueEqual(level.hasNeighborSignal(center), powered, "lever powers its support");
				for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, -2, -2), center.offset(2, 2, 2))) {
					boolean actual = RailNeighborSignalChecker.hasNeighborSignal(level, pos, level.getChunkAt(pos), scratchPos);
					helper.assertValueEqual(actual, vanillaSignal(level, pos), "neighbor signal at " + pos);
				}
			}
		}
		BlockPos first = new BlockPos(4, 3, 24);
		BlockPos last = first.east(5);
		BlockPos hopper = last.south();
		for (int i = 0; i <= 5; i++) {
			helper.setBlock(first.east(i).below(), Blocks.SMOOTH_STONE);
			helper.setBlock(first.east(i), Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST));
		}
		helper.setBlock(hopper, Blocks.HOPPER);
		for (BlockPos lever : new BlockPos[] { first.north(), hopper.south() }) {
			helper.setBlock(lever.below(), Blocks.SMOOTH_STONE);
			helper.setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
		}
		watched = helper.absolutePos(hopper);
		try {
			for (boolean direct : new boolean[] { false, true }) {
				for (boolean on : new boolean[] { true, false }) {
					optimized = vanilla = 0;
					helper.pullLever(direct ? hopper.south() : first.north());
					helper.assertBlockProperty(last, PoweredRailBlock.POWERED, !direct && on);
					helper.assertBlockProperty(hopper, HopperBlock.ENABLED, !direct || !on);
					if (trace) {
						helper.assertValueEqual(optimized > 0, !direct, "rail signal path");
						helper.assertValueEqual(vanilla > 0, direct, "vanilla signal path");
					}
				}
			}
		} finally {
			watched = null;
		}
		helper.succeed();
	}
}
