package RailOptimization.gametest.batch;

import RailOptimization.RailLogic;
import RailOptimization.LevelEpochAccess;
import RailOptimization.RailPaletteAccess;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.pathfinder.PathTypeCache;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.slf4j.LoggerFactory;

public final class RailBatchWriteTestCases {
	private static final Heightmap.Types[] HEIGHTMAPS = { Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE };

	public static void realLeverUsesMultiRailBatchesAndHonorsLimit(GameTestHelper helper) {
		realLeverBatch(helper, 8);
	}

	public static void extendedRangeLeverUsesMultiRailBatchesAndHonorsLimit(GameTestHelper helper) {
		realLeverBatch(helper, 64);
	}

	public static void lowerSupplySurvivesUpperCutoff(GameTestHelper helper) {
		boolean enabled = RailLogic.isOptimizationEnabled();
		try {
			RailLogic.setOptimizationEnabled(true);
			for (int x : new int[]{6, 16}) {
				BlockPos high = new BlockPos(x, 6, 4);
				BlockPos middle = high.west().below();
				BlockPos low = high.below(2);
				BlockPos west = high.west(2);
				BlockPos upperLever = high.north();
				BlockPos lowerLever = low.south();
				for (BlockPos pos : new BlockPos[]{high, middle, low, west, upperLever, lowerLever})
					helper.setBlock(pos.below(), Blocks.STONE);
				BlockState lever = Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR)
						.setValue(LeverBlock.FACING, Direction.NORTH);
				helper.setBlock(upperLever, lever);
				helper.setBlock(lowerLever, lever);
				BlockState rail = Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST);
				for (BlockPos pos : new BlockPos[]{low, middle, high, west})
					helper.setBlock(pos, rail);
				if (x == 16) helper.setBlock(west, Blocks.AIR);
				helper.assertBlockProperty(middle, PoweredRailBlock.SHAPE, RailShape.ASCENDING_WEST);
				helper.assertBlockProperty(low, PoweredRailBlock.SHAPE, RailShape.ASCENDING_WEST);
				helper.pullLever(lowerLever);
				helper.assertBlockProperty(high, PoweredRailBlock.POWERED, false);
				helper.assertBlockProperty(middle, PoweredRailBlock.POWERED, true);
				helper.pullLever(upperLever);
				helper.assertBlockProperty(high, PoweredRailBlock.POWERED, true);
				helper.pullLever(upperLever);
				helper.assertBlockProperty(high, PoweredRailBlock.POWERED, false);
				helper.assertBlockProperty(middle, PoweredRailBlock.POWERED, true);
				helper.assertBlockProperty(low, PoweredRailBlock.POWERED, true);
			}
		} finally {
			RailLogic.setOptimizationEnabled(enabled);
		}
		helper.succeed();
	}

	@SuppressWarnings("null")
	private static void realLeverBatch(GameTestHelper helper, int limit) {
		BlockPos[] rails = new BlockPos[limit * 2 + 3];
		for (int i = 0; i < rails.length; i++) {
			rails[i] = new BlockPos(2 + i, 3, 4);
			helper.assertTrue(helper.getBounds().contains(net.minecraft.world.phys.Vec3.atCenterOf(helper.absolutePos(rails[i]))), Component.literal("Batch rail outside structure"));
			helper.setBlock(rails[i].below(), Blocks.SMOOTH_STONE);
			helper.setBlock(rails[i], Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST));
		}
		BlockPos lever = rails[limit + 1].north();
		helper.setBlock(lever.below(), Blocks.SMOOTH_STONE);
		helper.setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR)
				.setValue(LeverBlock.FACING, Direction.NORTH));
		helper.startSequence().thenIdle(2).thenExecute(() -> {
			boolean previousEnabled = RailLogic.isOptimizationEnabled();
			int previousLimit = RailBatchTestAccess.powerLimit();
			RailLogic.setOptimizationEnabled(true);
			RailLogic.setRailPowerLimit(limit);
			try {
				long multiBefore = RailBatchWriteAudit.multiRailBatches;
				long writesBefore = RailBatchWriteAudit.writes;
				RailBatchWriteAudit.enabled = true;
				for (int toggle = 0; toggle < 4; toggle++) {
					helper.pullLever(lever);
					for (int i = 0; i < rails.length; i++)
						helper.assertBlockProperty(rails[i], PoweredRailBlock.POWERED,
								(toggle & 1) == 0 && i > 0 && i < rails.length - 1);
				}
				helper.assertTrue(RailBatchWriteAudit.multiRailBatches - multiBefore == 4 && RailBatchWriteAudit.writes - writesBefore == 4L * (limit * 2 + 1),
						Component.literal("Real lever did not execute four actual multi-rail batches"));
				LoggerFactory.getLogger(RailBatchWriteTestCases.class).info(
						"Real lever batch audit: powerLimit={}, multi-rail batches={}, writes={}, range endpoints remain off",
						limit, RailBatchWriteAudit.multiRailBatches - multiBefore, RailBatchWriteAudit.writes - writesBefore);
			} finally {
				RailBatchWriteAudit.enabled = false;
				RailLogic.setOptimizationEnabled(previousEnabled);
				RailLogic.setRailPowerLimit(previousLimit);
			}
		}).thenSucceed();
	}

	@SuppressWarnings("null")
	public static void groupedWritesAreDeferredAndPreserveSectionState(GameTestHelper helper) {
		BlockPos origin = helper.absolutePos(new BlockPos(16, 4, 4));
		origin = origin.offset(Math.floorMod(15 - origin.getX(), 16), Math.floorMod(15 - origin.getY(), 16), 0);
		List<BlockState> variants = new ArrayList<>();
		for (PoweredRailBlock block : new PoweredRailBlock[] { (PoweredRailBlock) Blocks.POWERED_RAIL, (PoweredRailBlock) Blocks.ACTIVATOR_RAIL }) {
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				if (!state.getValue(PoweredRailBlock.POWERED)) {
					BlockState target = state.setValue(PoweredRailBlock.POWERED, true);
					helper.assertTrue(state.isAir() == target.isAir() && state.isRandomlyTicking() == target.isRandomlyTicking()
							&& state.getFluidState() == target.getFluidState() && !LightEngine.hasDifferentLightProperties(state, target),
							Component.literal("Rail POWERED changed Section or lighting predicates"));
					for (Heightmap.Types type : HEIGHTMAPS)
						helper.assertTrue(type.isOpaque().test(state) == type.isOpaque().test(target),
								Component.literal("Rail POWERED changed heightmap predicate"));
					variants.add(state);
				}
			}
		}
		BlockPos[] rails = new BlockPos[17];
		for (int i = 0; i < rails.length; i++)
			rails[i] = origin.offset(i, i % 2, 0);
		RailBatchTestAccess.Context context = new RailBatchTestAccess.Context(8);
		long writesBefore = RailBatchWriteAudit.writes;
		long multiBefore = RailBatchWriteAudit.multiRailBatches;
		long groupsBefore = RailBatchWriteAudit.sectionGroups;
		for (int variantOffset : new int[] { 0, 17 }) {
			for (int i = 0; i < rails.length; i++) {
				helper.getLevel().setBlock(rails[i], variants.get((i + variantOffset) % variants.size()),
						Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
			}
			for (boolean powered : new boolean[] { true, false }) {
				context.reset();
				context.memo.beginWalk(helper.getLevel());
				IdentityHashMap<LevelChunkSection, short[]> counts = new IdentityHashMap<>();
				IdentityHashMap<LevelChunk, Boolean> chunks = new IdentityHashMap<>();
				int[][] heights = new int[rails.length][HEIGHTMAPS.length];
				RailBatchWriteAudit.clientUpdates.clear();
				List<BlockPos> expectedClientUpdates = new ArrayList<>();
				var level = helper.getLevel();
				PathTypeCache freshPaths = new PathTypeCache();
				for (int i = 0; i < rails.length; i++) {
					BlockPos rail = rails[i];
					LevelChunk chunk = helper.getLevel().getChunkAt(rail);
					FullChunkStatus status = chunk.getFullStatus();
					if (status != null && status.isOrAfter(FullChunkStatus.BLOCK_TICKING))
						expectedClientUpdates.add(rail);
					level.getPathTypeCache().getOrCompute(level, rail);
					LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(rail.getY()));
					counts.putIfAbsent(section, counts(section));
					if (chunks.put(chunk, true) == null)
						chunk.tryMarkSaved();
					for (int h = 0; h < HEIGHTMAPS.length; h++)
						heights[i][h] = chunk.getHeight(HEIGHTMAPS[h], rail.getX() & 15, rail.getZ() & 15);
					BlockState previous = helper.getLevel().getBlockState(rail);
					context.changeList.queue(rail, previous, powered);
				}
				for (int i = 0; i < rails.length; i++) {
					helper.assertTrue(helper.getLevel().getBlockState(rails[i]) == context.changeList.state(i),
							Component.literal("Writer did not defer its writes"));
					helper.assertTrue(context.getBlockState(helper.getLevel(), rails[i]).getValue(PoweredRailBlock.POWERED) == powered,
							Component.literal("Planning view lost a pending POWERED state"));
				}
				long epoch = LevelEpochAccess.get(helper.getLevel());
				RailBatchTestAccess.beginLaneWrite();
				RailBatchWriteAudit.enabled = true;
				try {
					context.batchWriter.write(helper.getLevel(), context);
				} finally {
					RailBatchWriteAudit.enabled = false;
					RailBatchTestAccess.endLaneWrite();
				}
				helper.assertTrue(LevelEpochAccess.get(helper.getLevel()) == epoch,
						Component.literal("Own batch writes must not invalidate their memo epoch"));
				helper.assertTrue(!expectedClientUpdates.isEmpty() && RailBatchWriteAudit.clientUpdates.equals(expectedClientUpdates),
						Component.literal("Batch client updates differ from Level.setBlock eligibility"));
				for (int i = 0; i < rails.length; i++) {
					BlockPos rail = rails[i];
					LevelChunk chunk = helper.getLevel().getChunkAt(rail);
					helper.assertTrue(helper.getLevel().getBlockState(rail) == context.changeList.state(i).setValue(PoweredRailBlock.POWERED, powered),
							Component.literal("Batch changed something besides POWERED"));
					helper.assertTrue(context.changeList.state(i).getCollisionShape(level, rail).isEmpty()
							&& level.getBlockState(rail).getCollisionShape(level, rail).isEmpty(),
							Component.literal("Rail POWERED changed collision shape"));
					helper.assertTrue(level.getPathTypeCache().getOrCompute(level, rail) == freshPaths.getOrCompute(level, rail),
							Component.literal("Rail POWERED left a stale path type"));
					for (int h = 0; h < HEIGHTMAPS.length; h++)
						helper.assertTrue(heights[i][h] == chunk.getHeight(HEIGHTMAPS[h], rail.getX() & 15, rail.getZ() & 15),
								Component.literal("Batch changed heightmap"));
				}
				for (LevelChunk chunk : chunks.keySet())
					helper.assertTrue(chunk.isUnsaved(), Component.literal("Batch chunk was not marked unsaved"));
				for (var entry : counts.entrySet()) {
					helper.assertTrue(Arrays.equals(entry.getValue(), counts(entry.getKey())), Component.literal("Batch changed Section counters"));
					FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
					try {
						entry.getKey().write(buffer);
						LevelChunkSection decoded = new LevelChunkSection(helper.getLevel().palettedContainerFactory());
						decoded.read(buffer);
						for (int y = 0; y < 16; y++)
							for (int z = 0; z < 16; z++)
								for (int x = 0; x < 16; x++) {
									helper.assertTrue(decoded.getBlockState(x, y, z) == entry.getKey().getBlockState(x, y, z),
											Component.literal("Batch Section serialization mismatch"));
								}
					} finally {
						buffer.release();
					}
				}
			}
		}
		helper.assertTrue(RailBatchWriteAudit.writes - writesBefore == 68 && RailBatchWriteAudit.multiRailBatches - multiBefore == 4
				&& RailBatchWriteAudit.sectionGroups - groupsBefore >= 8, Component.literal("Actual grouped writer was not exercised"));
		LoggerFactory.getLogger(RailBatchWriteTestCases.class).info(
				"Rail batch audit: writes={}, multi-rail batches={}, Section groups={}, variants={}; deferred planning/counts/heights/dirty/serialization verified",
				RailBatchWriteAudit.writes - writesBefore, RailBatchWriteAudit.multiRailBatches - multiBefore, RailBatchWriteAudit.sectionGroups - groupsBefore,
				variants.size());
		helper.succeed();
	}

	@SuppressWarnings("unchecked")
	public static void paletteBatchHandlesResizesAndGlobalIds(GameTestHelper helper) {
		List<BlockState> fillers = new ArrayList<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			if (block != Blocks.POWERED_RAIL && block != Blocks.ACTIVATOR_RAIL) {
				fillers.addAll(block.getStateDefinition().getPossibleStates());
			}
			if (fillers.size() >= 300)
				break;
		}
		List<BlockState> targets = new ArrayList<>();
		for (Block block : new Block[] { Blocks.POWERED_RAIL, Blocks.ACTIVATOR_RAIL }) {
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				if (state.getValue(PoweredRailBlock.POWERED))
					targets.add(state);
			}
		}
		var strategy = helper.getLevel().palettedContainerFactory().blockStatesStrategy();
		BlockState off = Blocks.POWERED_RAIL.defaultBlockState();
		BlockState on = off.setValue(PoweredRailBlock.POWERED, true);
		var packed = new PalettedContainer<BlockState>(off, strategy);
		packed.set(1, 0, 0, on);
		long[] row = { BlockPos.asLong(-16, -16, -16), BlockPos.asLong(-1, -16, -16),
				BlockPos.asLong(-15, -16, -16), BlockPos.asLong(-1, -1, -1) };
		((RailPaletteAccess<BlockState>) (Object) packed).railoptimization$setBatch(row,
				new BlockState[] { on, on, off, on }, new int[] { 1, 2, 3, -1 }, 0, new int[4]);
		helper.assertTrue(packed.bitsPerEntry() == 4, Component.literal("Expected a four-bit palette"));
		var restored = PalettedContainer.unpack(strategy, packed.pack(strategy)).getOrThrow();
		for (int cell = 0; cell < 4096; ++cell) {
			BlockState expected = cell == 0 || cell == 15 || cell == 4095 ? on : off;
			int x = cell & 15, y = cell >> 8, z = (cell >> 4) & 15;
			if (packed.get(x, y, z) != expected || restored.get(x, y, z) != expected)
				helper.fail(Component.literal("Four-bit rail write mismatch at cell " + cell));
		}
		for (int fillerCount : new int[] { 0, 9, 15, 31, 63, 127, 255, 300 }) {
			BlockState original = Blocks.POWERED_RAIL.defaultBlockState();
			PalettedContainer<BlockState> palette = new PalettedContainer<>(original, strategy);
			for (int index = 0; index < fillerCount; ++index) {
				int cell = 1024 + index;
				palette.set(cell & 15, cell >> 8, (cell >> 4) & 15, fillers.get(index));
			}
			checkPaletteReads(helper, palette, palette);
			for (int step : new int[] { 1, -1 }) {
				PalettedContainer<BlockState> batch = palette.copy();
				PalettedContainer<BlockState> reference = palette.copy();
				int beforeBits = batch.bitsPerEntry();
				long[] positions = new long[targets.size()];
				int[] next = new int[targets.size()];
				int[] ids = new int[targets.size()];
				BlockState[] states = targets.toArray(BlockState[]::new);
				for (int index = 0; index < positions.length; ++index) {
					int cell = 17 + 37 * index;
					positions[index] = BlockPos.asLong(cell & 15, cell >> 8, (cell >> 4) & 15);
					next[index] = index + step < positions.length ? index + step : -1;
					reference.set(cell & 15, cell >> 8, (cell >> 4) & 15, states[index]);
				}
				int first = step > 0 ? 0 : positions.length - 1;
				((RailPaletteAccess<BlockState>) (Object) batch).railoptimization$setBatch(positions, states, next, first, ids);
				checkPaletteReads(helper, batch, reference);
				PalettedContainer<BlockState> saved = PalettedContainer.unpack(strategy, batch.pack(strategy)).getOrThrow();
				for (int y = 0; y < 16; ++y)
					for (int z = 0; z < 16; ++z)
						for (int x = 0; x < 16; ++x) {
							helper.assertTrue(batch.get(x, y, z) == reference.get(x, y, z) && saved.get(x, y, z) == reference.get(x, y, z),
									Component.literal("Palette batch or disk representation differs at fillerCount=" + fillerCount + ", step=" + step));
						}
				if (fillerCount == 0)
					helper.assertTrue(beforeBits == 0 && batch.bitsPerEntry() > 0, Component.literal("Zero-bit resize was not exercised"));
				if (fillerCount == 255)
					helper.assertTrue(beforeBits == 8 && batch.bitsPerEntry() > 8, Component.literal("Local-to-global resize was not exercised"));
				LoggerFactory.getLogger(RailBatchWriteTestCases.class).info(
						"Palette batch: fillers={}, step={}, bits {}->{}, 4096 cells and disk roundtrip match normal setters",
						fillerCount, step, beforeBits, batch.bitsPerEntry());
			}
		}
		helper.succeed();
	}

	@SuppressWarnings("unchecked")
	private static void checkPaletteReads(GameTestHelper helper, PalettedContainer<BlockState> palette, PalettedContainer<BlockState> reference) {
		var reader = (RailPaletteAccess<BlockState>) (Object) palette;
		for (int y = 0; y < 16; ++y)
			for (int z = 0; z < 16; ++z)
				for (int x = 0; x < 16; ++x)
					if (reader.railoptimization$getBlock(x - 32, y - 64, z + 16) != reference.get(x, y, z))
						helper.fail(Component.literal("Palette read mismatch at " + x + "," + y + "," + z + " with " + palette.bitsPerEntry() + " bits"));
	}

	private static short[] counts(LevelChunkSection section) {
		String[] names = { "nonEmptyBlockCount", "fluidCount", "tickingBlockCount", "tickingFluidCount" };
		short[] result = new short[names.length];
		try {
			for (int i = 0; i < names.length; i++) {
				Field field = LevelChunkSection.class.getDeclaredField(names[i]);
				field.setAccessible(true);
				result[i] = field.getShort(section);
			}
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException(exception);
		}
		return result;
	}

	@SuppressWarnings("unchecked")
	public static void platformSnapshotCaptureUsesNormalWrites(GameTestHelper helper) {
		try {
			Field capturing = net.minecraft.world.level.Level.class.getField("captureBlockSnapshots");
			List<Object> snapshots = (List<Object>) net.minecraft.world.level.Level.class.getField("capturedBlockSnapshots").get(helper.getLevel());
			boolean previousCapture = capturing.getBoolean(helper.getLevel());
			int previousSize = snapshots.size();
			BlockState original = Blocks.POWERED_RAIL.defaultBlockState();
			RailBatchTestAccess.Context context = new RailBatchTestAccess.Context(8);
			context.memo.beginWalk(helper.getLevel());
			for (int index = 0; index < 2; ++index) {
				BlockPos pos = helper.absolutePos(new BlockPos(4 + index, 3, 4));
				helper.getLevel().setBlock(pos, original, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
				context.changeList.queue(pos, original, true);
			}
			long writesBefore = RailBatchWriteAudit.writes;
			long fallbackBefore = RailBatchWriteAudit.fallbackBatches;
			RailBatchWriteAudit.clientUpdates.clear();
			RailBatchWriteAudit.enabled = true;
			RailBatchTestAccess.beginLaneWrite();
			try {
				capturing.setBoolean(helper.getLevel(), true);
				context.batchWriter.write(helper.getLevel(), context);
			} finally {
				capturing.setBoolean(helper.getLevel(), previousCapture);
				RailBatchWriteAudit.enabled = false;
				RailBatchTestAccess.endLaneWrite();
			}
			try {
				helper.assertTrue(snapshots.size() - previousSize == 2 && RailBatchWriteAudit.writes == writesBefore
						&& RailBatchWriteAudit.fallbackBatches == fallbackBefore + 1 && RailBatchWriteAudit.clientUpdates.isEmpty(),
						Component.literal("Platform snapshots bypassed, partially written, or notified clients early"));
				for (int index = 0; index < 2; ++index) {
					Object snapshot = snapshots.get(previousSize + index);
					BlockPos pos = (BlockPos) snapshot.getClass().getMethod("getPos").invoke(snapshot);
					helper.assertTrue(pos.asLong() == context.changeList.position(index)
							&& snapshot.getClass().getMethod("getState").invoke(snapshot) == original
							&& helper.getLevel().getBlockState(pos) == original.setValue(PoweredRailBlock.POWERED, true),
							Component.literal("Captured rail snapshot lost its position or original state"));
					snapshot.getClass().getMethod("restore").invoke(snapshot);
					helper.assertTrue(helper.getLevel().getBlockState(pos) == original, Component.literal("Rail snapshot could not be restored"));
				}
			} finally {
				snapshots.subList(previousSize, snapshots.size()).clear();
			}
			LoggerFactory.getLogger(RailBatchWriteTestCases.class).info("Platform batch capture: two normal snapshots, no early client update, both restored");
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException(failure);
		}
		helper.succeed();
	}
}
