package RailOptimization;

import net.minecraft.world.level.chunk.Palette;

public final class RailPaletteIds {
	private RailPaletteIds() {}

	public static <T> int idFor(Palette<T> palette, T target, Object container) {
		return palette.idFor(target);
	}
}
