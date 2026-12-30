package RailOptimization.mixin;

import RailOptimization.RailNeighborPolicy;
import RailOptimization.RailNotificationBatch;
import RailOptimization.RailPaletteAccess;
import RailOptimization.RailStateAccess;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(PalettedContainer.class)
public abstract class PalettedContainerMixin<T> implements RailPaletteAccess<T>, PaletteResize<T> {
	@Shadow
	private volatile PalettedContainer.Data<T> data;

	@Shadow
	public abstract void acquire();

	@Shadow
	public abstract void release();

	@Override
	public T railoptimization$getBlock(int x, int y, int z) {
		PalettedContainer.Data<T> current = data;
		BitStorage storage = current.storage();
		int row = ((y & 15) << 4) | (z & 15);
		int id = storage.getClass() == SimpleBitStorage.class && storage.getBits() == 4
				? (int) (storage.getRaw()[row] >>> ((x & 15) << 2)) & 15
				: storage.get((row << 4) | (x & 15));
		return current.palette().valueFor(id);
	}

	@Override
	public int railoptimization$scanSignal(int cell, int[] offsets, int start, int mask) {
		PalettedContainer.Data<T> current = data;
		BitStorage storage = current.storage();
		if (storage.getClass() != SimpleBitStorage.class || storage.getBits() != 4) return start;
		long[] raw = storage.getRaw();
		Palette<T> palette = current.palette();
		for (int i = start; i < offsets.length; i++) {
			int next = cell + offsets[i];
			int id = (int) (raw[next >>> 4] >>> ((next & 15) << 2)) & 15;
			if ((((RailStateAccess) palette.valueFor(id)).railoptimization$neighborFlags() & mask) != mask) return i;
		}
		return offsets.length;
	}

	@Override
	public int railoptimization$scanShape(int lx, int ly, int lz, int index, RailNotificationBatch batch) {
		PalettedContainer.Data<T> current = data;
		BitStorage storage = current.storage();
		Palette<T> palette = current.palette();
		int row = (ly << 4) | lz;
		if (storage.getClass() == SimpleBitStorage.class && storage.getBits() == 4) {
			long[] raw = storage.getRaw();
			int shift = lx << 2;
			do {
				int id = (int) (raw[row + SHAPE_ROW_DELTA[index]] >>> (shift + SHAPE_SHIFT_DELTA[index])) & 15;
				BlockState state = (BlockState) palette.valueFor(id);
				++index;
				if ((((RailStateAccess) (Object) state).railoptimization$neighborFlags() & RailNeighborPolicy.SKIP_PP) == 0) {
					batch.setScannedState(state);
					return index;
				}
			} while (index < SHAPE_ROW_DELTA.length);
			return -1;
		}
		int cell = (row << 4) | lx;
		do {
			BlockState state = (BlockState) palette.valueFor(storage.get(cell + SHAPE_CELL_DELTA[index]));
			++index;
			if ((((RailStateAccess) (Object) state).railoptimization$neighborFlags() & RailNeighborPolicy.SKIP_PP) == 0) {
				batch.setScannedState(state);
				return index;
			}
		} while (index < SHAPE_CELL_DELTA.length);
		return -1;
	}

	@Override
	public int railoptimization$scanNeighbor(int lx, int ly, int lz, int mask, RailNotificationBatch batch) {
		PalettedContainer.Data<T> current = data;
		BitStorage storage = current.storage();
		Palette<T> palette = current.palette();
		int row = (ly << 4) | lz;
		if (storage.getClass() == SimpleBitStorage.class && storage.getBits() == 4) {
			long[] raw = storage.getRaw();
			int shift = lx << 2;
			do {
				int dir = Integer.numberOfTrailingZeros(mask);
				mask &= mask - 1;
				int id = (int) (raw[row + UPDATE_ROW_DELTA[dir]] >>> (shift + UPDATE_SHIFT_DELTA[dir])) & 15;
				BlockState state = (BlockState) palette.valueFor(id);
				if ((((RailStateAccess) (Object) state).railoptimization$neighborFlags() & RailNeighborPolicy.SKIP_NC) == 0) {
					batch.setScannedState(state);
					return (dir << 6) | mask;
				}
			} while (mask != 0);
			return -1;
		}
		int cell = (row << 4) | lx;
		do {
			int dir = Integer.numberOfTrailingZeros(mask);
			mask &= mask - 1;
			BlockState state = (BlockState) palette.valueFor(storage.get(cell + UPDATE_CELL_DELTA[dir]));
			if ((((RailStateAccess) (Object) state).railoptimization$neighborFlags() & RailNeighborPolicy.SKIP_NC) == 0) {
				batch.setScannedState(state);
				return (dir << 6) | mask;
			}
		} while (mask != 0);
		return -1;
	}

	@Override
	public void railoptimization$setBatch(long[] positions, T[] targets, int[] next, int first, int[] paletteIds) {
		acquire();
		try {
			PalettedContainer.Data<T> initial;
			do {
				initial = data;
				@SuppressWarnings("null")
				T previousTarget = null;
				int id = 0;
				for (int index = first; index >= 0; index = next[index]) {
					T target = targets[index];
					if (target != previousTarget) {
						id = data.palette().idFor(target, this);
						previousTarget = target;
					}
					paletteIds[index] = id;
				}
			} while (data != initial);

			BitStorage storage = initial.storage();
			if (storage.getClass() == SimpleBitStorage.class && storage.getBits() == 4) {
				long[] raw = storage.getRaw();
				for (int index = first; index >= 0; index = next[index]) {
					long position = positions[index];
					int row = ((int) (position & 15) << 4) | (int) ((position >>> 12) & 15);
					int shift = (int) ((position >>> 38) & 15) << 2;
					raw[row] = (raw[row] & ~(15L << shift)) | ((long) paletteIds[index] << shift);
				}
				return;
			}
			for (int index = first; index >= 0; index = next[index]) {
				long position = positions[index];
				int cell = ((int) (position & 15) << 8) | ((int) ((position >>> 12) & 15) << 4) | (int) ((position >>> 38) & 15);
				storage.set(cell, paletteIds[index]);
			}
		} finally {
			release();
		}
	}
}
