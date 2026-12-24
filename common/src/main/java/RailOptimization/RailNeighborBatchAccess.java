package RailOptimization;

import org.jspecify.annotations.Nullable;

public interface RailNeighborBatchAccess {
	@Nullable RailNotificationBatch railoptimization$currentBatch();

	boolean railoptimization$canBatch(int taskBound);

	void railoptimization$enqueueBatch(RailNotificationBatch batch);
}
