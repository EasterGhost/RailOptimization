package RailOptimization;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

final class RailBatchWriter {
	private static final long SECTION_MASK = ~BlockPos.asLong(15, 15, 15);
	private static final int FLAGS = Block.UPDATE_MOVE_BY_PISTON | Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	private final RailChangeList changes;
	private final long[] positions;
	private final BlockState[] targets;
	private final long[] groupKeys;
	private final int[] groups;
	private final int[] first;
	private final int[] next;
	private final int[] paletteIds;
	private final LevelChunk[] chunks;
	private final LevelChunkSection[] sections;
	private final boolean[] clientUpdates;
	private final MutableBlockPos cursor = new MutableBlockPos();

	RailBatchWriter(RailChangeList changes) {
		this.changes = changes;
		positions = changes.positions();
		int capacity = positions.length;
		targets = changes.targets();
		groupKeys = new long[capacity];
		groups = new int[capacity];
		first = new int[capacity];
		next = new int[capacity];
		paletteIds = new int[capacity];
		chunks = new LevelChunk[capacity];
		sections = new LevelChunkSection[capacity];
		clientUpdates = new boolean[capacity];
	}

	@SuppressWarnings("null")
	void write(Level level, RailUpdateContext context) {
		if (!(level instanceof ServerLevel server) || !changes.onlyVanillaRails() || !RailLithiumCompatibility.supportsBatchWrites()) {
			writeFallback(level, context);
			return;
		}
		int groupCount = 0;
		try {
			int previousGroup = 0;
			LevelChunk previousChunk = null;
			int previousChunkX = 0;
			int previousChunkZ = 0;
			for (int index = 0; index < changes.size(); ++index) {
				long position = positions[index];
				long key = position & SECTION_MASK;
				int group = previousGroup;
				if (group >= groupCount || groupKeys[group] != key) {
					group = 0;
					while (group < groupCount && groupKeys[group] != key) {
						++group;
					}
				}
				if (group == groupCount) {
					int chunkX = BlockPos.getX(position) >> 4;
					int chunkZ = BlockPos.getZ(position) >> 4;
					if (previousChunk == null || previousChunkX != chunkX || previousChunkZ != chunkZ) {
						previousChunk = level.getChunk(chunkX, chunkZ);
						previousChunkX = chunkX;
						previousChunkZ = chunkZ;
					}
					groupKeys[group] = key;
					chunks[group] = previousChunk;
					sections[group] = previousChunk.getSection(previousChunk.getSectionIndex(BlockPos.getY(position)));
					FullChunkStatus status = previousChunk.getFullStatus();
					clientUpdates[group] = status != null && status.isOrAfter(FullChunkStatus.BLOCK_TICKING);
					first[group] = -1;
					++groupCount;
				}
				groups[index] = group;
				previousGroup = group;
				next[index] = first[group];
				first[group] = index;
			}

			for (int group = 0; group < groupCount; ++group) {
				writeSection(sections[group], first[group]);
				chunks[group].markUnsaved();
			}
			var chunkSource = server.getChunkSource();
			for (int index = 0; index < changes.size(); ++index) {
				cursor.set(BlockPos.getX(positions[index]), BlockPos.getY(positions[index]), BlockPos.getZ(positions[index]));
				BlockState previous = changes.state(index);
				BlockState target = targets[index];
				int group = groups[index];
				RailLithiumCompatibility.afterSectionWrite(sections[group], cursor, previous, target);
				if (clientUpdates[group]) {
					chunkSource.blockChanged(cursor);
				}
				context.memo.confirm(positions[index], RailPath.isPowered(target), context.railPowerLimit);
			}
		} finally {
			Arrays.fill(chunks, 0, groupCount, null);
			Arrays.fill(sections, 0, groupCount, null);
		}
	}

	@SuppressWarnings("unchecked")
	private void writeSection(LevelChunkSection section, int firstIndex) {
		((RailPaletteAccess<BlockState>) (Object) section.getStates()).railoptimization$setBatch(positions, targets, next, firstIndex, paletteIds);
	}

	@SuppressWarnings("null")
	private void writeFallback(Level level, RailUpdateContext context) {
		for (int index = 0; index < changes.size(); ++index) {
			cursor.set(BlockPos.getX(positions[index]), BlockPos.getY(positions[index]), BlockPos.getZ(positions[index]));
			level.setBlock(cursor, targets[index], FLAGS);
			context.memo.confirm(positions[index], RailPath.isPowered(targets[index]), context.railPowerLimit);
		}
	}
}
