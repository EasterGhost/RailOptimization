package RailOptimization.mixin;

import RailOptimization.RailPaletteAccess;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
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
