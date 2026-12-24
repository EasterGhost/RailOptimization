package RailOptimization.neoforge;

import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.EventBus;
import net.neoforged.bus.ListenerList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent;
import org.jspecify.annotations.Nullable;

public final class NeoForgeRailCompatibility {
	private static final @Nullable ListenerList NEIGHBOR_LISTENERS = findNeighborListeners();

	private NeoForgeRailCompatibility() {
	}

	private static @Nullable ListenerList findNeighborListeners() {
		var bus = NeoForge.EVENT_BUS;
		if (bus.getClass() != EventBus.class) return null;
		try {
			var method = EventBus.class.getDeclaredMethod("getListenerList", Class.class);
			if (!method.trySetAccessible()) return null;
			return method.invoke(bus, NeighborNotifyEvent.class) instanceof ListenerList listeners ? listeners : null;
		} catch (ReflectiveOperationException | SecurityException ignored) {
			return null;
		}
	}

	public static boolean canSkipNeighborEvent() {
		return NEIGHBOR_LISTENERS != null && NEIGHBOR_LISTENERS.getListeners().length == 0;
	}

	public static boolean isCompatibleRail(BlockState state, PoweredRailBlock source) {
		if (state.is(source)) return true;
		return state.getBlock() instanceof PoweredRailBlock rail
				&& rail.isActivatorRail() == source.isActivatorRail();
	}
}
