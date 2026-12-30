package RailOptimization;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import org.jspecify.annotations.Nullable;

public final class RailNeighborSignalChecker {
	private static final Direction[] SGN_DIR = new Direction[] { Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST,
			Direction.EAST };
	private static final Direction[][] EXCLUDING_ORIGIN = createDirectSignalDirections();

	private static final int[] DIRECT_OFFSETS = RailPaletteAccess.cellDeltas(SGN_DIR);
	private static final int[][] EXCLUDING_OFFSETS = java.util.Arrays.stream(EXCLUDING_ORIGIN).map(RailPaletteAccess::cellDeltas).toArray(int[][]::new);

	private RailNeighborSignalChecker() {
	}

	public static @Nullable Boolean notificationSignal(Level level, BlockPos pos) {
		if (!(level.neighborUpdater instanceof RailNeighborBatchAccess access)) return null;
		RailNotificationBatch batch = access.railoptimization$currentBatch();
		if (batch == null) return null;
		LevelChunk chunk = batch.notifiedChunk(pos);
		if (chunk == null || !inBounds(level, pos)) return null;
		return hasNeighborSignal(level, pos, chunk, batch.probe);
	}

	private static boolean inBounds(Level level, BlockPos pos) {
		int x = pos.getX();
		int z = pos.getZ();
		return level.isInsideBuildHeight(pos)
				&& ChunkPos.isValid((x - 2) >> 4, (z - 2) >> 4) && ChunkPos.isValid((x + 2) >> 4, (z + 2) >> 4);
	}

	public static boolean hasNeighborSignal(Level level, BlockPos pos, LevelChunk chunk, MutableBlockPos scratchPos) {
		return check(level, pos, scratchPos, chunk, pos.getX() >> 4, pos.getZ() >> 4, null, false);
	}

	static boolean hasNeighborSignalFast(Level level, BlockPos pos, MutableBlockPos scratchPos, LevelChunk chunk, int chunkX, int chunkZ) {
		return hasNeighborSignalFast(level, pos, scratchPos, chunk, chunkX, chunkZ, null);
	}

	static boolean hasNeighborSignalFast(Level level, BlockPos pos, MutableBlockPos scratchPos, LevelChunk chunk, int chunkX, int chunkZ,
			@Nullable Direction travel) {
		return check(level, pos, scratchPos, chunk, chunkX, chunkZ, travel, true);
	}

	private static boolean check(Level level, BlockPos pos, MutableBlockPos scratchPos, LevelChunk chunk, int chunkX, int chunkZ,
			@Nullable Direction travel, boolean skipOrigin) {
		Direction[] directions = travel == null ? SGN_DIR : EXCLUDING_ORIGIN[travel.ordinal()];
		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();

		int localX = x & 15;
		int localZ = z & 15;
		if (localX >= 2 && localX <= 13 && localZ >= 2 && localZ <= 13) {
			return hasNeighborSignalInChunk(level, chunk, x, y, z, scratchPos, directions, skipOrigin,
					travel == null ? DIRECT_OFFSETS : EXCLUDING_OFFSETS[travel.ordinal()]);
		}
		if (skipOrigin && !inBounds(level, pos)) return level.hasNeighborSignal(pos);
		return hasNeighborSignalInWindow(level, chunk, chunkX, chunkZ, x, y, z, scratchPos, directions, skipOrigin);
	}

	@SuppressWarnings("null")
	private static boolean hasNeighborSignalInWindow(Level level, LevelChunk chunk, int chunkX, int chunkZ, int x, int y, int z,
			MutableBlockPos scratchPos, Direction[] directions, boolean skipOrigin) {
		int origin = (chunkX & 1) | ((chunkZ & 1) << 1);
		LevelChunk chunk00 = origin == 0 ? chunk : null;
		LevelChunk chunk10 = origin == 1 ? chunk : null;
		LevelChunk chunk01 = origin == 2 ? chunk : null;
		LevelChunk chunk11 = origin == 3 ? chunk : null;
		for (Direction direction : directions) {
			int neighborX = x + direction.getStepX();
			int neighborY = y + direction.getStepY();
			int neighborZ = z + direction.getStepZ();
			int slot = ((neighborX >> 4) & 1) | ((neighborZ >> 3) & 2);
			LevelChunk readChunk = switch (slot) {
				case 0 -> chunk00;
				case 1 -> chunk10;
				case 2 -> chunk01;
				default -> chunk11;
			};
			if (readChunk == null) {
				readChunk = level.getChunk(neighborX >> 4, neighborZ >> 4);
				switch (slot) {
					case 0 -> chunk00 = readChunk;
					case 1 -> chunk10 = readChunk;
					case 2 -> chunk01 = readChunk;
					default -> chunk11 = readChunk;
				}
			}
			BlockState neighborState = RailPaletteAccess.getBlock(readChunk, neighborX, neighborY, neighborZ);
			int flags = signalFlags(neighborState);
			if ((flags & RailNeighborPolicy.NO_OUTPUT) == 0
					&& neighborState.getSignal(level, scratchPos.set(neighborX, neighborY, neighborZ), direction) > 0) return true;
			if ((flags & RailNeighborPolicy.NO_CONDUCTION) != 0
					|| !neighborState.isRedstoneConductor(level, scratchPos.set(neighborX, neighborY, neighborZ))) continue;
			int first = 0;
			if (((neighborX - 1) & 15) < 14 && ((neighborZ - 1) & 15) < 14 && ((neighborY - 1) & 15) < 14) {
				LevelChunkSection section = readChunk.getSection(readChunk.getSectionIndex(neighborY));
				first = scanDirect(section, neighborX, neighborY, neighborZ, direction, skipOrigin);
				if (first == (skipOrigin ? SGN_DIR.length - 1 : SGN_DIR.length)) continue;
			}
			Direction[] direct = skipOrigin ? EXCLUDING_ORIGIN[direction.ordinal()] : SGN_DIR;
			for (int i = first; i < direct.length; ++i) {
				Direction directDirection = direct[i];
				int directX = neighborX + directDirection.getStepX();
				int directY = neighborY + directDirection.getStepY();
				int directZ = neighborZ + directDirection.getStepZ();
				slot = ((directX >> 4) & 1) | ((directZ >> 3) & 2);
				readChunk = switch (slot) {
					case 0 -> chunk00;
					case 1 -> chunk10;
					case 2 -> chunk01;
					default -> chunk11;
				};
				if (readChunk == null) {
					readChunk = level.getChunk(directX >> 4, directZ >> 4);
					switch (slot) {
						case 0 -> chunk00 = readChunk;
						case 1 -> chunk10 = readChunk;
						case 2 -> chunk01 = readChunk;
						default -> chunk11 = readChunk;
					}
				}
				BlockState directState = RailPaletteAccess.getBlock(readChunk, directX, directY, directZ);
				if ((signalFlags(directState) & RailNeighborPolicy.NO_OUTPUT) != 0) continue;
				if (directState.getDirectSignal(level, scratchPos.set(directX, directY, directZ), directDirection) > 0) return true;
			}
		}
		return false;
	}

	@SuppressWarnings("null")
	private static boolean hasNeighborSignalInChunk(Level level, LevelChunk chunk, int x, int y, int z, MutableBlockPos scratchPos,
			Direction[] directions, boolean skipOrigin, int[] offsets) {
		int localY = y & 15;
		LevelChunkSection[] sections = chunk.getSections();
		int index = chunk.getSectionIndex(y);
		LevelChunkSection section = index >= 0 && index < sections.length ? sections[index] : null;
		LevelChunkSection adjacent = section;
		if (localY < 2 || localY > 13) {
			int next = index + (localY < 2 ? -1 : 1);
			adjacent = next >= 0 && next < sections.length ? sections[next] : null;
		}
		for (int n = 0; n < directions.length; ++n) {
			if (n > 0 && section != null && localY >= 1 && localY <= 14) {
				int cell = (localY << 8) | ((z & 15) << 4) | (x & 15);
				n = ((RailPaletteAccess<?>) (Object) section.getStates()).railoptimization$scanSignal(cell, offsets, n,
						RailNeighborPolicy.NO_OUTPUT | RailNeighborPolicy.NO_CONDUCTION);
				if (n == directions.length) break;
			}
			Direction direction = directions[n];
			int neighborX = x + direction.getStepX();
			int neighborY = y + direction.getStepY();
			int neighborZ = z + direction.getStepZ();
			BlockState neighborState = readSection(section, adjacent, y, neighborX, neighborY, neighborZ);
			int flags = signalFlags(neighborState);
			if ((flags & RailNeighborPolicy.NO_OUTPUT) == 0
					&& neighborState.getSignal(level, scratchPos.set(neighborX, neighborY, neighborZ), direction) > 0) return true;
			if ((flags & RailNeighborPolicy.NO_CONDUCTION) != 0
					|| !neighborState.isRedstoneConductor(level, scratchPos.set(neighborX, neighborY, neighborZ))) continue;

			Direction[] direct = skipOrigin ? EXCLUDING_ORIGIN[direction.ordinal()] : SGN_DIR;
			int first = 0;
			if (section != null && section == adjacent) {
				first = scanDirect(section, neighborX, neighborY, neighborZ, direction, skipOrigin);
			}
			for (int i = first; i < direct.length; ++i) {
				Direction directDirection = direct[i];
				int directX = neighborX + directDirection.getStepX();
				int directY = neighborY + directDirection.getStepY();
				int directZ = neighborZ + directDirection.getStepZ();
				BlockState directState = readSection(section, adjacent, y, directX, directY, directZ);
				if ((signalFlags(directState) & RailNeighborPolicy.NO_OUTPUT) != 0) continue;
				if (directState.getDirectSignal(level, scratchPos.set(directX, directY, directZ), directDirection) > 0) return true;
			}
		}
		return false;
	}

	private static int scanDirect(LevelChunkSection section, int x, int y, int z, Direction direction, boolean skipOrigin) {
		int cell = ((y & 15) << 8) | ((z & 15) << 4) | (x & 15);
		int[] offsets = skipOrigin ? EXCLUDING_OFFSETS[direction.ordinal()] : DIRECT_OFFSETS;
		return ((RailPaletteAccess<?>) (Object) section.getStates()).railoptimization$scanSignal(cell, offsets, 0, RailNeighborPolicy.NO_OUTPUT);
	}

	private static int signalFlags(BlockState state) {
		return ((RailStateAccess) (Object) state).railoptimization$neighborFlags();
	}

	private static BlockState readSection(@Nullable LevelChunkSection section, @Nullable LevelChunkSection adjacent, int originY, int x, int y, int z) {
		if (section != adjacent && (y >> 4) != (originY >> 4)) section = adjacent;
		return section == null ? Blocks.AIR.defaultBlockState() : RailPaletteAccess.getBlock(section, x, y, z);
	}

	private static Direction[][] createDirectSignalDirections() {
		Direction[][] directions = new Direction[Direction.values().length][];
		for (Direction direction : SGN_DIR) {
			Direction opposite = direction.getOpposite();
			Direction[] directDirections = new Direction[SGN_DIR.length - 1];
			int index = 0;
			for (Direction directDirection : SGN_DIR) {
				if (directDirection != opposite) {
					directDirections[index++] = directDirection;
				}
			}
			directions[direction.ordinal()] = directDirections;
		}
		return directions;
	}
}
