package RailOptimization;

import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;

public final class RailPaletteIds {
	private RailPaletteIds() {}

	@SuppressWarnings("unchecked")
	public static <T> int idFor(Palette<T> palette, T target, Object container) {
		return palette.idFor(target, (PaletteResize<T>) container);
	}
}
