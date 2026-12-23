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
	// Only ordinary NC tasks use a nonnegative six-direction mask.
	private static final byte PP = -1;
	private static final byte SINGLE_NC = -2;
	private static final Direction[] SHAPE_ORDER = { Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH, Direction.DOWN, Direction.UP };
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
	private int directionIndex;
	private @Nullable BlockPos origin;
	private @Nullable LevelChunk readChunk;
	private int readChunkX;
	private int readChunkZ;
	private @Nullable LevelChunkSection readSection;
	private int readSectionY;
	private boolean eastWest;

	private RailNotificationBatch(int railCount) {
		int capacity = railCount * 4 + 2;
		positions = new long[capacity];
		shapes = new BlockState[capacity];
		tasks = new byte[capacity];
		// Cover the contiguous rail columns plus one target beyond each end.
		seen = new byte[Integer.highestOneBit(railCount + 1) << 1];
		columnMask = seen.length - 1;
	}

	static boolean tryNotify(Level level, RailShape shape, int firstCount, int secondCount, RailChangeList changes) {
		RailNeighborBatchAccess updater = (RailNeighborBatchAccess) level.neighborUpdater;
		int count = changes.size();
		if (!updater.railoptimization$canBatch(count * 9 + 2) || level.enabledFeatures().contains(FeatureFlags.REDSTONE_EXPERIMENTS)) {
			return false;
		}
		for (int index = 0; index < count; ++index) {
			Block block = changes.state(index).getBlock();
			if (block != Blocks.POWERED_RAIL && block != Blocks.ACTIVATOR_RAIL)
				return false;
		}
		RailNotificationBatch batch = POOL.get().pollFirst();
		if (batch == null || batch.positions.length < count * 4 + 2)
			batch = new RailNotificationBatch(count);
		batch.size = batch.cost = batch.current = batch.directionIndex = 0;
		batch.prepareColumns(shape);
		batch.plan(level, firstCount, secondCount, changes);
		updater.railoptimization$enqueueBatch(batch);
		return true;
	}

	private void plan(Level level, int firstCount, int secondCount, RailChangeList changes) {
		int secondStart = firstCount + 1;
		int secondEnd = firstCount + secondCount;
		boolean endpoint = !changes.hasSlope() && firstCount == 0 && secondCount > 0;
		source = changes.state(0).getBlock();
		long sourcePosition = changes.position(0);
		if (eastWest) {
			for (int index = firstCount; index >= 1; --index)
				rail(level, changes, index);
			if (endpoint)
				single(sourcePosition, Direction.WEST);
			for (int index = secondEnd; index >= secondStart; --index)
				rail(level, changes, index);
			appendNeighbors(level, sourcePosition, endpoint ? Direction.WEST : null);
		} else {
			appendNeighbors(level, sourcePosition, endpoint ? Direction.SOUTH : null);
			branch(level, changes, secondStart, secondEnd);
			if (endpoint)
				single(sourcePosition, Direction.SOUTH);
			branch(level, changes, 1, firstCount);
		}
		shape(changes, 0);
		support(level, changes, 0);
	}

	private void branch(Level level, RailChangeList changes, int start, int end) {
		for (int index = start; index <= end; ++index)
			appendNeighbors(level, changes.position(index), null);
		for (int index = end; index >= start; --index) {
			shape(changes, index);
			support(level, changes, index);
		}
	}

	private void rail(Level level, RailChangeList changes, int index) {
		appendNeighbors(level, changes.position(index), null);
		shape(changes, index);
		support(level, changes, index);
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
		// Out-of-plane neighbors have a unique source. In-plane targets span at most Y +/- 2 per column.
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

	private void single(long position, Direction direction) {
		++cost;
		long target = BlockPos.asLong(BlockPos.getX(position) + direction.getStepX(), BlockPos.getY(position), BlockPos.getZ(position) + direction.getStepZ());
		if (!mark(column(target), BlockPos.getY(target)))
			return;
		positions[size] = target;
		tasks[size++] = SINGLE_NC;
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
			if (task == PP) {
				if (origin == null)
					origin = BlockPos.of(positions[current]);
				Direction direction = SHAPE_ORDER[directionIndex++];
				BlockState previous = neighborState(level, probe.setWithOffset(origin, direction));
				skipped = previous == Blocks.AIR.defaultBlockState();
				if (!skipped)
					dispatchShape(level, previous, direction.getOpposite(), probe.immutable(), origin, shapes[current]);
			} else {
				long position = positions[current];
				int x = BlockPos.getX(position);
				int y = BlockPos.getY(position);
				int z = BlockPos.getZ(position);
				int mask = task;
				BlockState state;
				do {
					if (mask == SINGLE_NC) {
						probe.set(x, y, z);
						mask = 0;
					} else {
						Direction direction = NeighborUpdater.UPDATE_ORDER[Integer.numberOfTrailingZeros(mask)];
						mask &= mask - 1;
						probe.set(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ());
					}
					state = neighborState(level, probe);
					skipped = ((RailStateAccess) (Object) state).railoptimization$skipRailNC();
				} while (skipped && mask != 0);
				directionIndex = mask == 0 ? NeighborUpdater.UPDATE_ORDER.length : 0;
				if (!skipped) {
					// Publish the resume point before a callback can enqueue nested work.
					if (task != SINGLE_NC)
						tasks[current] = (byte) mask;
					NeighborUpdater.executeUpdate(level, state, probe.immutable(), source, null, false);
				}
			}
			if (directionIndex == NeighborUpdater.UPDATE_ORDER.length) {
				++current;
				directionIndex = 0;
				origin = null;
			}
			if (current == size) {
				release();
				return false;
			}
			// Yield after every real callback so nested updates run before the next target.
		} while (skipped);
		return true;
	}

	@SuppressWarnings("null")
	BlockState neighborState(Level level, BlockPos pos) {
		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();
		int chunkX = x >> 4;
		int chunkZ = z >> 4;
		int sectionY = y >> 4;
		LevelChunkSection section = readSection;
		if (section == null || chunkX != readChunkX || chunkZ != readChunkZ || sectionY != readSectionY) {
			if (!level.isInValidBounds(pos))
				return level.getBlockState(pos);
			LevelChunk chunk = readChunk;
			if (chunk == null || chunkX != readChunkX || chunkZ != readChunkZ) {
				readChunk = chunk = level.getChunk(chunkX, chunkZ);
				readChunkX = chunkX;
				readChunkZ = chunkZ;
			}
			readSection = section = chunk.getSection(chunk.getSectionIndex(y));
			readSectionY = sectionY;
		}
		return section.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : section.getBlockState(x & 15, y & 15, z & 15);
	}

	// NeighborUpdater.executeShapeUpdate with the live target already read and fixed UPDATE_CLIENTS flags.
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
		readChunk = null;
		readSection = null;
		Arrays.fill(shapes, 0, size, null);
		ArrayDeque<RailNotificationBatch> pool = POOL.get();
		if (pool.size() < 4)
			pool.addFirst(this);
	}

	@SuppressWarnings("null")
	@Override
	public void forEachUpdatedPos(@NonNull Consumer<BlockPos> output) {
		BlockPos source = BlockPos.of(positions[current]);
		if (tasks[current] == SINGLE_NC) {
			output.accept(source);
		} else if (tasks[current] == PP) {
			for (int index = directionIndex; index < SHAPE_ORDER.length; ++index)
				output.accept(source.relative(SHAPE_ORDER[index]));
		} else {
			for (int mask = tasks[current]; mask != 0; mask &= mask - 1) {
				output.accept(source.relative(NeighborUpdater.UPDATE_ORDER[Integer.numberOfTrailingZeros(mask)]));
			}
		}
	}
}
