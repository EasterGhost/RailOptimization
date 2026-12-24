package RailOptimization.gametest.batch;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

public final class RailBatchWriteAudit {
	public static boolean enabled;
	public static long writes;
	public static long sectionGroups;
	public static long multiRailBatches;
	public static long fallbackBatches;
	public static final List<BlockPos> clientUpdates = new ArrayList<>();

	private RailBatchWriteAudit() {
	}
}
