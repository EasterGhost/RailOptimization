package RailOptimization;

import java.lang.reflect.Method;
import java.util.SplittableRandom;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;

public class RailDirectionalPathGameTest {
	@SuppressWarnings("null")
	@GameTest(environment = "railoptimization-gametest:serial_195", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 20)
	public void directionalSearchMatchesVanillaSnapshots(GameTestHelper helper) {
		Level level = helper.getLevel();
		BlockPos origin = helper.absolutePos(new BlockPos(10, 12, 10));
		helper.assertValueEqual(true, helper.getBounds().contains(net.minecraft.world.phys.Vec3.atCenterOf(origin.offset(-10, -11, -10))), "snapshot query lower bound");
		helper.assertValueEqual(true, helper.getBounds().contains(net.minecraft.world.phys.Vec3.atCenterOf(origin.offset(10, 11, 10))), "snapshot query upper bound");
		int originalLimit = RailLogicTestAccess.currentPowerLimit();
		int queries = 0;
		try {
			Method vanillaSearch = PoweredRailBlock.class.getDeclaredMethod("findPoweredRailSignal",
					Level.class, BlockPos.class, BlockState.class, boolean.class, int.class);
			vanillaSearch.setAccessible(true);
			RailLogic.setRailPowerLimit(8);
			SplittableRandom random = new SplittableRandom(0x5241494C);
			for (Block block : new Block[]{Blocks.POWERED_RAIL, Blocks.ACTIVATOR_RAIL}) {
				PoweredRailBlock rail = (PoweredRailBlock) block;
				Block other = block == Blocks.POWERED_RAIL ? Blocks.ACTIVATOR_RAIL : Blocks.POWERED_RAIL;
				for (boolean eastWest : new boolean[]{true, false}) {
					RailShape[] shapes = eastWest
							? new RailShape[]{RailShape.EAST_WEST, RailShape.ASCENDING_EAST, RailShape.ASCENDING_WEST}
							: new RailShape[]{RailShape.NORTH_SOUTH, RailShape.ASCENDING_NORTH, RailShape.ASCENDING_SOUTH};
					for (int board = 0; board < 32; ++board) {
						for (int column = -8; column <= 8; ++column) {
							boolean railBelow = false;
							for (int height = -9; height <= 9; ++height) {
								int choice = random.nextInt(20);
								BlockState cell = choice == 0 ? Blocks.REDSTONE_BLOCK.defaultBlockState()
										: choice == 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
								if (choice >= 6 && !railBelow) {
									PoweredRailBlock cellRail = (PoweredRailBlock) (choice < 9 ? other : block);
									RailShape shape = RailShape.values()[random.nextInt(6)];
									cell = cellRail.defaultBlockState().setValue(PoweredRailBlock.SHAPE, shape)
											.setValue(PoweredRailBlock.POWERED, random.nextInt(10) != 0);
								}
								railBelow = cell.getBlock() instanceof PoweredRailBlock;
								BlockPos cellPos = queryPosition(origin, eastWest, column, height);
								if (railBelow) level.setBlock(cellPos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
								level.setBlock(cellPos, cell, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
							}
						}
						level.setBlock(origin.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						level.setBlock(origin.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						for (RailShape shape : shapes) {
							BlockState root = rail.defaultBlockState().setValue(PoweredRailBlock.SHAPE, shape);
							level.setBlock(origin, root, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
							for (boolean forward : new boolean[]{true, false}) {
								for (int distance : new int[]{0, 3, 7}) {
									boolean expected = (boolean) vanillaSearch.invoke(rail, level, origin, root, forward, distance);
									RailUpdateContext context = new RailUpdateContext(8 - distance);
									for (int repeat = 0; repeat < 2; ++repeat) {
										boolean actual = RailSignalSearcher.remainingPower(rail, level, origin, root, forward, context) >= 0;
										helper.assertValueEqual(expected, actual, block + ": board=" + board + ", root=" + shape
												+ ", forward=" + forward + ", distance=" + distance + ", repeat=" + repeat);
										++queries;
									}
								}
							}
						}
					}
					clearQuerySnapshot(level, origin, eastWest);
					for (int limit : new int[]{1, 8, 64}) {
						RailLogic.setRailPowerLimit(limit);
						BlockState root = rail.defaultBlockState().setValue(PoweredRailBlock.SHAPE, shapes[0]);
						BlockState powered = root.setValue(PoweredRailBlock.SHAPE, shapes[2]).setValue(PoweredRailBlock.POWERED, true);
						BlockPos primary = queryPosition(origin, eastWest, eastWest ? 1 : -1, 0);
						level.setBlock(origin, root, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						level.setBlock(origin.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						level.setBlock(primary, Blocks.AIR.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						level.setBlock(primary.below(), powered, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						level.setBlock(primary.below(2), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						helper.assertValueEqual(false, level.hasNeighborSignal(primary), "primary candidate is not directly powered");
						helper.assertValueEqual(true, level.hasNeighborSignal(primary.below()), "lower candidate is directly powered");
						helper.assertValueEqual(limit - 1, RailSignalSearcher.remainingPower(rail, level, origin, root, false,
								new RailUpdateContext(limit)), "lower candidate costs one step, eastWest=" + eastWest + ", limit=" + limit);
					}
					clearQuerySnapshot(level, origin, eastWest);
					RailLogic.setRailPowerLimit(8);
				}
			}
			helper.assertValueEqual(4608, queries, "cold and warm vanilla query comparisons");
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Unable to compare vanilla rail search", exception);
		} finally {
			clearQuerySnapshot(level, origin, true);
			clearQuerySnapshot(level, origin, false);
			RailLogic.setRailPowerLimit(originalLimit);
		}
		helper.succeed();
	}

	private static BlockPos queryPosition(BlockPos origin, boolean eastWest, int column, int height) {
		return origin.offset(eastWest ? column : 0, height, eastWest ? 0 : column);
	}

	@SuppressWarnings("null")
	private static void clearQuerySnapshot(Level level, BlockPos origin, boolean eastWest) {
		for (int column = -8; column <= 8; ++column) {
			for (int height = -9; height <= 9; ++height) {
				level.setBlock(queryPosition(origin, eastWest, column, height), Blocks.AIR.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
			}
		}
	}

	@SuppressWarnings("null")
	@GameTest(environment = "railoptimization-gametest:serial_193", maxTicks = 20)
	public void knownBackDirectionMatchesTwoDirectionCheck(GameTestHelper helper) {
		assertAxisClassification(helper);
		Level level = helper.getLevel();
		BlockPos previousPos = helper.absolutePos(new BlockPos(4, 4, 4));
		int cases = 0;
		try {
			Method vanillaSearch = PoweredRailBlock.class.getDeclaredMethod("findPoweredRailSignal",
					Level.class, BlockPos.class, BlockState.class, boolean.class, int.class);
			vanillaSearch.setAccessible(true);
			level.setBlock(previousPos.below(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
			for (Block block : new Block[]{Blocks.POWERED_RAIL, Blocks.ACTIVATOR_RAIL}) {
				for (RailShape shape : PoweredRailBlock.SHAPE.getPossibleValues()) {
					BlockState state = block.defaultBlockState().setValue(PoweredRailBlock.SHAPE, shape);
					for (boolean forward : new boolean[]{true, false}) {
						boolean ew = shape == RailShape.EAST_WEST || shape == RailShape.ASCENDING_EAST || shape == RailShape.ASCENDING_WEST;
						BlockState previous = state.setValue(PoweredRailBlock.SHAPE, ew ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH).setValue(PoweredRailBlock.POWERED, true);
						level.setBlock(previousPos, previous, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
						for (int height = -2; height <= 2; ++height) {
							BlockPos pos = previousPos.offset(ew ? (forward ? -1 : 1) : 0, height, ew ? 0 : (forward ? 1 : -1));
							boolean expected = (boolean) vanillaSearch.invoke(block, level, pos, state, true, 7)
									|| (boolean) vanillaSearch.invoke(block, level, pos, state, false, 7);
							boolean actual = RailPath.connectsBackTo(shape.ordinal(), forward, pos.getY(), previousPos.getY());
							helper.assertValueEqual(expected, actual, block + ": " + shape + ", forward=" + forward + ", height=" + height);
							++cases;
						}
					}
				}
			}
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Unable to compare vanilla reverse connections", exception);
		}
		helper.assertValueEqual(120, cases, "directional geometry cases");
		helper.succeed();
	}

	private static void assertAxisClassification(GameTestHelper helper) {
		int cases = 0;
		for (RailShape expected : RailShape.values()) {
			for (RailShape actual : RailShape.values()) {
				boolean mismatched = expected == RailShape.EAST_WEST
						? actual == RailShape.NORTH_SOUTH || actual == RailShape.ASCENDING_NORTH || actual == RailShape.ASCENDING_SOUTH
						: actual == RailShape.EAST_WEST || actual == RailShape.ASCENDING_EAST || actual == RailShape.ASCENDING_WEST;
				helper.assertValueEqual(mismatched, RailPath.isMismatchedRailAxis(expected, actual.ordinal()), "axis classification: " + expected + " -> " + actual);
				++cases;
			}
		}
		helper.assertValueEqual(100, cases, "axis classification cases");
	}
}
