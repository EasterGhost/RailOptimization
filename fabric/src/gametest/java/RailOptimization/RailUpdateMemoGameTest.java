package RailOptimization;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.RailShape;

public class RailUpdateMemoGameTest {
	private static final long OLD_EPOCH_PERIOD = 1L << Integer.SIZE;

	@GameTest(environment = "railoptimization-gametest:serial_194", maxTicks = 20)
	public void memoEntriesMatchModelAcrossLimitsAndEpochs(GameTestHelper helper) {
		try {
			Method check = RailUpdateMemo.class.getDeclaredMethod("checkEntry", long.class, int.class, boolean.class);
			check.setAccessible(true);
			for (int limit : new int[]{1, 8, 64}) {
				for (RailShape shape : new RailShape[]{RailShape.EAST_WEST, RailShape.NORTH_SOUTH}) {
					for (boolean powered : new boolean[]{false, true}) {
						BlockPos origin = new BlockPos(-12_345_678, 64, 12_345_678);
						RailUpdateMemo candidate = new RailUpdateMemo();
						Map<Long, MemoEntry> reference = new HashMap<>();
						candidate.beginWalk(helper.getLevel());
						for (int delta = -limit; delta <= limit; ++delta) {
							BlockPos pos = memoPathPosition(origin, shape, delta);
							reference.put(pos.asLong(), new MemoEntry(LevelEpochAccess.get(helper.getLevel()), powered, limit));
							candidate.confirm(pos, powered, limit);
							assertMemoMatches(helper, check, reference, candidate, pos, limit, powered);
						}
						for (int delta = -limit; delta <= limit; ++delta) {
							BlockPos pos = memoPathPosition(origin, shape, delta);
							assertMemoMatches(helper, check, reference, candidate, pos, limit, powered);
							assertMemoMatches(helper, check, reference, candidate, pos.above(), limit, powered);
							assertMemoMatches(helper, check, reference, candidate, pos, limit, !powered);
							assertMemoMatches(helper, check, reference, candidate, pos, limit == 64 ? 8 : 64, powered);
						}
						BlockPos last = memoPathPosition(origin, shape, limit);
						BlockPos upper = last.above();
						reference.put(upper.asLong(), new MemoEntry(LevelEpochAccess.get(helper.getLevel()), !powered, limit));
						candidate.confirm(upper, !powered, limit);
						assertMemoMatches(helper, check, reference, candidate, last, limit, powered);
						assertMemoMatches(helper, check, reference, candidate, upper, limit, !powered);
						reference.put(origin.asLong(), new MemoEntry(LevelEpochAccess.get(helper.getLevel()), !powered, limit));
						candidate.confirm(origin, !powered, limit);
						assertMemoMatches(helper, check, reference, candidate, origin, limit, !powered);
						assertMemoMatches(helper, check, reference, candidate, origin, limit, powered);
						BlockPos otherLine = shape == RailShape.EAST_WEST ? origin.south() : origin.east();
						reference.put(otherLine.asLong(), new MemoEntry(LevelEpochAccess.get(helper.getLevel()), powered, limit));
						candidate.confirm(otherLine, powered, limit);
						assertMemoMatches(helper, check, reference, candidate, otherLine, limit, powered);
						int replacementLimit = limit == 64 ? 8 : 64;
						reference.put(origin.asLong(), new MemoEntry(LevelEpochAccess.get(helper.getLevel()), powered, replacementLimit));
						candidate.confirm(origin, powered, replacementLimit);
						assertMemoMatches(helper, check, reference, candidate, origin, replacementLimit, powered);
						assertMemoMatches(helper, check, reference, candidate, origin, limit, !powered);
						RailUpdateMemo.onBlockStateChanged(helper.getLevel());
						assertMemoMatches(helper, check, reference, candidate, last, limit, powered);
						assertMemoMatches(helper, check, reference, candidate, upper, limit, !powered);
						assertMemoMatches(helper, check, reference, candidate, origin, limit, !powered);
						reference.put(origin.asLong(), new MemoEntry(LevelEpochAccess.get(helper.getLevel()), powered, limit));
						candidate.confirm(origin, powered, limit);
						assertMemoMatches(helper, check, reference, candidate, origin, limit, powered);
						assertMemoMatches(helper, check, reference, candidate, last, limit, powered);
					}
				}
			}
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Unable to compare memo entries with the independent model", exception);
		}
		helper.succeed();
	}

	private static BlockPos memoPathPosition(BlockPos origin, RailShape shape, int delta) {
		return shape == RailShape.EAST_WEST ? origin.offset(delta, Math.floorMod(delta, 3), 0)
				: origin.offset(0, Math.floorMod(delta, 3), delta);
	}

	private static void assertMemoMatches(GameTestHelper helper, Method check, Map<Long, MemoEntry> reference, RailUpdateMemo candidate,
			BlockPos pos, int limit, boolean powered) throws ReflectiveOperationException {
		MemoEntry entry = reference.get(pos.asLong());
		long epoch = LevelEpochAccess.get(helper.getLevel());
		int expected = entry == null ? 0 : entry.epoch == epoch && entry.limit == limit && entry.powered == powered ? 1 : -1;
		int actual = (int) check.invoke(candidate, pos.asLong(), limit, powered);
		helper.assertValueEqual(expected, actual, "memo at " + pos + ", limit=" + limit + ", powered=" + powered);
	}

	private record MemoEntry(long epoch, boolean powered, int limit) {
	}

	@GameTest(environment = "railoptimization-gametest:serial_110", maxTicks = 1)
	public void memoDoesNotAliasAfterOldEpochPeriod(GameTestHelper helper) {
		try {
			Method checkEntry = RailUpdateMemo.class.getDeclaredMethod(
					"checkEntry", long.class, int.class, boolean.class);
			checkEntry.setAccessible(true);

			var epoch = Level.class.getDeclaredField("railoptimization$blockChangeEpoch");
			epoch.setAccessible(true);
			long originalEpoch = LevelEpochAccess.get(helper.getLevel());
			try {
				long position = new BlockPos(12_345_678, 64, -12_345_678).asLong();
				RailUpdateMemo memo = new RailUpdateMemo();
				memo.beginWalk(helper.getLevel());
				memo.confirm(BlockPos.of(position), true, 8);

				helper.assertValueEqual(
						1,
						invokeCheck(checkEntry, memo, position),
						"memo match at the recorded epoch");
				epoch.setLong(helper.getLevel(), originalEpoch + OLD_EPOCH_PERIOD);
				helper.assertValueEqual(
						-1,
						invokeCheck(checkEntry, memo, position),
						"memo mismatch after the old 32-bit epoch period");
			} finally {
				epoch.setLong(helper.getLevel(), originalEpoch);
			}
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Unable to inspect RailUpdateMemo", exception);
		}
		helper.succeed();
	}

	@GameTest(environment = "railoptimization-gametest:serial_152", maxTicks = 1)
	public void memoRecoversAfterStaleEntriesFillTable(GameTestHelper helper) {
		try {
			Method checkEntry = RailUpdateMemo.class.getDeclaredMethod(
					"checkEntry", long.class, int.class, boolean.class);
			checkEntry.setAccessible(true);
			var capacityField = RailUpdateMemo.class.getDeclaredField("CAPACITY");
			capacityField.setAccessible(true);
			int memoCapacity = capacityField.getInt(null);

			RailUpdateMemo memo = new RailUpdateMemo();
			memo.beginWalk(helper.getLevel());
			for (int index = 0; index < memoCapacity; ++index) {
				RailUpdateMemo.onBlockStateChanged(helper.getLevel());
				memo.confirm(new BlockPos(index, 64, 0), true, 8);
			}

			RailUpdateMemo.onBlockStateChanged(helper.getLevel());
			long recoveredPosition = new BlockPos(memoCapacity, 64, 0).asLong();
			memo.confirm(BlockPos.of(recoveredPosition), true, 8);
			helper.assertValueEqual(
					1,
					invokeCheck(checkEntry, memo, recoveredPosition),
					"memo entry inserted after stale entries filled the table");
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Unable to inspect RailUpdateMemo", exception);
		}
		helper.succeed();
	}

	private static int invokeCheck(Method checkEntry, RailUpdateMemo memo, long position) throws ReflectiveOperationException {
		return (int) checkEntry.invoke(memo, position, 8, true);
	}
}
