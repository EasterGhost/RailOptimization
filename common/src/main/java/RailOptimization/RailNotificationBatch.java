package RailOptimization;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportUtil;
import net.minecraft.ReportedException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;
import net.minecraft.world.level.redstone.NeighborUpdater;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public final class RailNotificationBatch implements CollectingNeighborUpdater.NeighborUpdates {
	private static final byte PP = -1;
	private static final Direction[] SHAPE_ORDER = RailPaletteAccess.SHAPE_ORDER;
	private static final ThreadLocal<ArrayDeque<RailNotificationBatch>> POOL = ThreadLocal.withInitial(ArrayDeque::new);
	private static final int WEST = directionBit(Direction.WEST);
	private static final int EAST = directionBit(Direction.EAST);
	private static final int NORTH = directionBit(Direction.NORTH);
	private static final int SOUTH = directionBit(Direction.SOUTH);
	private static final int DOWN = directionBit(Direction.DOWN);
	private static final int UP = directionBit(Direction.UP);
	private final long[] positions;
	private final BlockState[] shapes;
	private final byte[] tasks;
	private final byte[] seen;
	private final int columnMask;
	private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
	private Block source;
	private int size;
	private int cost;
	private int current;
	private int shapeIndex;
	private @Nullable BlockPos origin;
	private @Nullable BlockPos neighborPos;
	private @Nullable BlockState neighborSnapshot;
	private @Nullable LevelChunk readChunk;
	private int readChunkX;
	private int readChunkZ;
	private @Nullable LevelChunkSection readSection;
	private int readSectionY;
	private @Nullable LevelChunkSection previousSection;
	private int previousSectionY;
	private boolean eastWest;

	private RailNotificationBatch(int railCount) {
		int capacity = railCount * 4 + 2;
		positions = new long[capacity];
		shapes = new BlockState[capacity];
		tasks = new byte[capacity];
		seen = new byte[Integer.highestOneBit(railCount + 1) << 1];
		columnMask = seen.length - 1;
	}

	static boolean tryNotify(Level level, RailShape shape, int split, RailChangeList changes) {
		RailNeighborBatchAccess updater = (RailNeighborBatchAccess) level.neighborUpdater;
		int count = changes.size();
		if (!changes.onlyVanillaRails() || !updater.railoptimization$canBatch(count * 9 + 2) || level.enabledFeatures().contains(FeatureFlags.REDSTONE_EXPERIMENTS)) {
			return false;
		}
		RailNotificationBatch batch = POOL.get().pollFirst();
		if (batch == null || batch.positions.length < count * 4 + 2)
			batch = new RailNotificationBatch(count);
		batch.size = batch.cost = batch.current = 0;
		batch.prepareColumns(shape);
		batch.plan(level, split, changes);
		updater.railoptimization$enqueueBatch(batch);
		return true;
	}

	private void plan(Level level, int split, RailChangeList changes) {
		boolean secondFirst = changes.secondBranchFirst(split, eastWest);
		int end = changes.size();
		boolean endpoint = changes.isFlatSourceAtFirstEnd(split);
		source = changes.state(0).getBlock();
		long sourcePosition = changes.position(0);
		if (!eastWest)
			appendNeighbors(level, sourcePosition, endpoint ? Direction.SOUTH : null);
		branch(level, changes, secondFirst ? split : 1, secondFirst ? end : split);
		if (endpoint) {
			positions[size] = sourcePosition;
			tasks[size++] = (byte) (eastWest ? WEST : SOUTH);
			++cost;
		}
		branch(level, changes, secondFirst ? 1 : split, secondFirst ? split : end);
		if (eastWest)
			appendNeighbors(level, sourcePosition, endpoint ? Direction.WEST : null);
		shape(changes, 0);
		support(level, changes, 0);
	}

	private void branch(Level level, RailChangeList changes, int start, int end) {
		if (eastWest) {
			for (int index = end - 1; index >= start; --index) {
				appendNeighbors(level, changes.position(index), null);
				shape(changes, index);
				support(level, changes, index);
			}
			return;
		}
		for (int index = start; index < end; ++index)
			appendNeighbors(level, changes.position(index), null);
		for (int index = end - 1; index >= start; --index) {
			shape(changes, index);
			support(level, changes, index);
		}
	}

	private void support(Level level, RailChangeList changes, int index) {
		long position = changes.position(index);
		appendNeighbors(level, BlockPos.asLong(BlockPos.getX(position), BlockPos.getY(position) - 1, BlockPos.getZ(position)), null);
		if (changes.isAscending(index)) {
			appendNeighbors(level, BlockPos.asLong(BlockPos.getX(position), BlockPos.getY(position) + 1, BlockPos.getZ(position)), null);
		}
	}

	private void appendNeighbors(Level level, long position, @Nullable Direction skipped) {
		++cost;
		int column = column(position);
		int y = (int) position & 7;
		int mask = eastWest ? NORTH | SOUTH : WEST | EAST;
		int negative = eastWest ? WEST : NORTH;
		int positive = eastWest ? EAST : SOUTH;
		int skip = skipped == null ? 0 : directionBit(skipped);
		if (negative != skip && mark((column - 1) & columnMask, y)) mask |= negative;
		if (positive != skip && mark((column + 1) & columnMask, y)) mask |= positive;
		int below = 1 << ((y - 1) & 7);
		int above = 1 << ((y + 1) & 7);
		int previous = seen[column];
		seen[column] = (byte) (previous | below | above);
		if ((previous & below) == 0) mask |= DOWN;
		if ((previous & above) == 0) mask |= UP;
		positions[size] = position;
		tasks[size++] = (byte) mask;
	}

	private void shape(RailChangeList changes, int index) {
		positions[size] = changes.position(index);
		shapes[size] = changes.target(index);
		tasks[size++] = PP;
		cost += SHAPE_ORDER.length;
	}

	public int taskCost() {
		return cost;
	}

	public BlockPos firstPosition() {
		return BlockPos.of(positions[0]);
	}

	@SuppressWarnings("null")
	@Override
	public boolean runNext(@NonNull Level level) {
		boolean skipped;
		do {
			int task = tasks[current];
			long position = positions[current];
			int x = BlockPos.getX(position);
			int y = BlockPos.getY(position);
			int z = BlockPos.getZ(position);
			int lx = x & 15;
			int ly = y & 15;
			int lz = z & 15;
			LevelChunkSection section = ((lx - 1) | (14 - lx) | (ly - 1) | (14 - ly) | (lz - 1) | (14 - lz)) >= 0
					? resolveSection(level, x, y, z) : null;
			if (section != null && section.hasOnlyAir()) {
				int flag = task == PP ? RailNeighborPolicy.SKIP_PP : RailNeighborPolicy.SKIP_NC;
				if ((((RailStateAccess) (Object) Blocks.AIR.defaultBlockState()).railoptimization$neighborFlags() & flag) != 0) {
					if (task == PP) {
						shapeIndex = 0;
						origin = null;
					}
					if (++current == size) {
						release();
						return false;
					}
					skipped = true;
					continue;
				}
				section = null;
			}
			boolean finished;
			if (section != null) {
				if (task == PP) {
					int next = RailPaletteAccess.scanShape(section, lx, ly, lz, shapeIndex, this);
					if (next < 0) {
						skipped = true;
						finished = true;
						shapeIndex = 0;
						origin = null;
					} else {
						skipped = false;
						Direction direction = SHAPE_ORDER[next - 1];
						finished = next == SHAPE_ORDER.length;
						shapeIndex = finished ? 0 : next;
						if (origin == null) origin = new BlockPos(x, y, z);
						dispatchShape(level, neighborSnapshot, direction.getOpposite(),
								new BlockPos(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ()), origin, shapes[current]);
						if (finished) origin = null;
					}
				} else {
					int result = RailPaletteAccess.scanNeighbor(section, lx, ly, lz, task, this);
					if (result < 0) {
						skipped = true;
						finished = true;
					} else {
						skipped = false;
						int remaining = result & 63;
						finished = remaining == 0;
						if (!finished) tasks[current] = (byte) remaining;
						Direction direction = NeighborUpdater.UPDATE_ORDER[result >>> 6];
						BlockPos target = new BlockPos(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ());
						neighborPos = target;
						NeighborUpdater.executeUpdate(level, neighborSnapshot, target, source, null, false);
						neighborPos = null;
					}
				}
			} else {
				int outcome = runBoundary(level, task, x, y, z);
				skipped = outcome < 0;
				finished = outcome != 0;
			}
			if (finished && ++current == size) {
				release();
				return false;
			}
		} while (skipped);
		return true;
	}

	@SuppressWarnings("null")
	private int runBoundary(Level level, int task, int x, int y, int z) {
		int nx, ny, nz;
		boolean skipped;
		boolean finished;
		if (task == PP) {
			int index = shapeIndex;
			Direction direction;
			BlockState previous;
			do {
				direction = SHAPE_ORDER[index++];
				nx = x + direction.getStepX();
				ny = y + direction.getStepY();
				nz = z + direction.getStepZ();
				previous = neighborState(level, nx, ny, nz);
				skipped = (((RailStateAccess) (Object) previous).railoptimization$neighborFlags() & RailNeighborPolicy.SKIP_PP) != 0;
			} while (skipped && index < SHAPE_ORDER.length);
			finished = index == SHAPE_ORDER.length;
			shapeIndex = finished ? 0 : index;
			if (!skipped) {
				if (origin == null) origin = new BlockPos(x, y, z);
				dispatchShape(level, previous, direction.getOpposite(), new BlockPos(nx, ny, nz), origin, shapes[current]);
			}
			if (finished) origin = null;
		} else {
			int mask = task;
			BlockState state;
			do {
				Direction direction = NeighborUpdater.UPDATE_ORDER[Integer.numberOfTrailingZeros(mask)];
				mask &= mask - 1;
				nx = x + direction.getStepX();
				ny = y + direction.getStepY();
				nz = z + direction.getStepZ();
				state = neighborState(level, nx, ny, nz);
				skipped = (((RailStateAccess) (Object) state).railoptimization$neighborFlags() & RailNeighborPolicy.SKIP_NC) != 0;
			} while (skipped && mask != 0);
			finished = mask == 0;
			if (!skipped) {
				if (!finished) tasks[current] = (byte) mask;
				BlockPos target = new BlockPos(nx, ny, nz);
				neighborPos = target;
				neighborSnapshot = state;
				NeighborUpdater.executeUpdate(level, state, target, source, null, false);
				neighborPos = null;
			}
		}
		return skipped ? -1 : finished ? 1 : 0;
	}

	public void setScannedState(BlockState state) {
		neighborSnapshot = state;
	}

	@Nullable LevelChunk notifiedChunk(BlockPos pos) {
		return neighborPos == pos && readChunkX == pos.getX() >> 4 && readChunkZ == pos.getZ() >> 4 ? readChunk : null;
	}

	public boolean consumeNeighbor(BlockPos pos, BlockState state) {
		if (neighborPos != pos || neighborSnapshot != state) return false;
		neighborPos = null;
		return true;
	}

	private @Nullable LevelChunkSection resolveSection(Level level, int x, int y, int z) {
		int chunkX = x >> 4;
		int chunkZ = z >> 4;
		int sectionY = y >> 4;
		LevelChunkSection section = readSection;
		if (section == null || chunkX != readChunkX || chunkZ != readChunkZ || sectionY != readSectionY) {
			return switchSection(level, x, y, z);
		}
		return section;
	}

	@SuppressWarnings("null")
	BlockState neighborState(Level level, int x, int y, int z) {
		LevelChunkSection section = resolveSection(level, x, y, z);
		if (section == null) return Blocks.VOID_AIR.defaultBlockState();
		return section.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : RailPaletteAccess.getBlock(section, x, y, z);
	}

	@SuppressWarnings("null")
	private @Nullable LevelChunkSection switchSection(Level level, int x, int y, int z) {
		int chunkX = x >> 4;
		int chunkZ = z >> 4;
		int sectionY = y >> 4;
		LevelChunk chunk = readChunk;
		LevelChunkSection section;
		if (chunk == null || chunkX != readChunkX || chunkZ != readChunkZ) {
			if (!level.isInValidBounds(probe.set(x, y, z))) return null;
			readChunk = chunk = level.getChunk(chunkX, chunkZ);
			readChunkX = chunkX;
			readChunkZ = chunkZ;
			previousSection = null;
			section = chunk.getSection(chunk.getSectionIndex(y));
		} else {
			if (sectionY == previousSectionY && previousSection != null) return previousSection;
			if (!level.isInsideBuildHeight(y)) return null;
			section = chunk.getSection(chunk.getSectionIndex(y));
			previousSection = readSection;
			previousSectionY = readSectionY;
		}
		readSectionY = sectionY;
		return readSection = section;
	}

	private static void dispatchShape(Level level, BlockState previous, Direction from, BlockPos target, BlockPos origin, BlockState rail) {
		try {
			BlockState next = previous.updateShape(level, level, target, from, origin, rail, level.getRandom());
			Block.updateOrDestroy(previous, next, level, target, Block.UPDATE_CLIENTS, Block.UPDATE_LIMIT - 1);
		} catch (Throwable error) {
			CrashReport report = CrashReport.forThrowable(error, "Exception while updating neighbour shapes");
			CrashReportUtil.populateBlockDetails(report.addCategory("Block being updated"), level, target, previous);
			CrashReportUtil.populateBlockDetails(report.addCategory("Neighbor block"), level, origin, rail);
			throw new ReportedException(report);
		}
	}

	private static int directionBit(Direction direction) {
		for (int i = 0; i < NeighborUpdater.UPDATE_ORDER.length; ++i)
			if (NeighborUpdater.UPDATE_ORDER[i] == direction) return 1 << i;
		throw new IllegalArgumentException();
	}

	private int column(long position) {
		return (eastWest ? BlockPos.getX(position) : BlockPos.getZ(position)) & columnMask;
	}

	private boolean mark(int column, int y) {
		int bit = 1 << (y & 7);
		int previous = seen[column];
		seen[column] = (byte) (previous | bit);
		return (previous & bit) == 0;
	}

	private void prepareColumns(RailShape shape) {
		eastWest = RailPath.RAIL_AXIS[shape.ordinal()] == RailPath.AXIS_EAST_WEST;
		Arrays.fill(seen, (byte) 0);
	}

	private void release() {
		neighborSnapshot = null;
		readChunk = null;
		readSection = null;
		previousSection = null;
		ArrayDeque<RailNotificationBatch> pool = POOL.get();
		if (pool.size() < 4)
			pool.addFirst(this);
	}

	@SuppressWarnings("null")
	@Override
	public void forEachUpdatedPos(@NonNull Consumer<BlockPos> output) {
		BlockPos source = BlockPos.of(positions[current]);
		if (tasks[current] == PP) {
			for (int index = shapeIndex; index < SHAPE_ORDER.length; ++index)
				output.accept(source.relative(SHAPE_ORDER[index]));
		} else {
			for (int mask = tasks[current]; mask != 0; mask &= mask - 1) {
				output.accept(source.relative(NeighborUpdater.UPDATE_ORDER[Integer.numberOfTrailingZeros(mask)]));
			}
		}
	}
}
