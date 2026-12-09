package RailOptimization;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.slf4j.LoggerFactory;

final class RailLithiumCompatibility {
	private static final Adapter ADAPTER = resolve();

	private record Adapter(boolean supported, MethodHandle listener,
			MethodHandle onChange) {
	}

	private RailLithiumCompatibility() {
	}

	static boolean supportsBatchWrites() {
		return ADAPTER.supported;
	}

	static void afterSectionWrite(LevelChunkSection section, BlockPos pos, BlockState previous, BlockState target) {
		try {
			if (ADAPTER.listener != null) {
				Object listener = ADAPTER.listener.invokeExact((Object) section);
				if (listener != null) {
					ADAPTER.onChange.invokeExact(listener, (Object) section, pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, previous, target);
				}
			}
		} catch (Throwable failure) {
			throw propagate(failure);
		}
	}

	private static Adapter resolve() {
		ClassLoader loader = RailLithiumCompatibility.class.getClassLoader();
		if (loader.getResource("net/caffeinemc/mods/lithium/common/block/BlockCountingSection.class") == null) {
			// Lithium 0.11–0.12 owns per-flag section listeners in the older namespace.
			// Its normal block-state write updates both the tracker and its listening mask.
			boolean legacyTracker = loader.getResource("me/jellysquid/mods/lithium/common/block/BlockListeningSection.class") != null;
			return new Adapter(!legacyTracker, null, null);
		}
		try {
			MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			Class<?> listening = Class.forName("net.caffeinemc.mods.lithium.common.block.BlockListeningSection", false, loader);
			if (!listening.isAssignableFrom(LevelChunkSection.class)) return new Adapter(true, null, null);
			Class<?> callback = Class.forName("net.caffeinemc.mods.lithium.common.tracking.block.ChunkSectionChangeCallback", false, loader);
			MethodHandle listener;
			if (loader.getResource("net/caffeinemc/mods/lithium/common/world/section/LithiumSectionData.class") != null) {
				Class<?> section = Class.forName("net.caffeinemc.mods.lithium.common.world.section.LithiumSectionData", false, loader);
				Class<?> data = Class.forName("net.caffeinemc.mods.lithium.common.world.section.LithiumSectionData$SectionData", false, loader);
				listener = MethodHandles.filterReturnValue(lookup.findVirtual(section, "lithium$getSectionData", MethodType.methodType(data)),
						lookup.findVirtual(data, "getChangeListener", MethodType.methodType(callback)));
			} else {
				// Older Lithium keeps its listener directly on the transformed section.
				var field = java.util.Arrays.stream(LevelChunkSection.class.getDeclaredFields()).filter(f -> f.getType() == callback).findFirst()
						.orElseThrow(() -> new NoSuchFieldException(callback.getName()));
				listener = MethodHandles.privateLookupIn(LevelChunkSection.class, MethodHandles.lookup()).unreflectGetter(field);
			}
			MethodHandle onChange;
			try {
				onChange = lookup.findVirtual(callback, "onBlockChange", MethodType.methodType(void.class, listening, int.class, int.class, int.class,
						BlockState.class, BlockState.class));
			} catch (NoSuchMethodException olderLithium) {
				onChange = MethodHandles.dropArguments(lookup.findVirtual(callback, "onBlockChange", MethodType.methodType(void.class, listening)),
						2, int.class, int.class, int.class, BlockState.class, BlockState.class);
			}
			return new Adapter(true, listener.asType(MethodType.methodType(Object.class, Object.class)),
					onChange.asType(MethodType.methodType(void.class, Object.class, Object.class, int.class, int.class, int.class, BlockState.class, BlockState.class)));
		} catch (ReflectiveOperationException | LinkageError failure) {
			LoggerFactory.getLogger(RailLithiumCompatibility.class).warn("Unsupported Lithium write hooks; using normal rail writes", failure);
			return new Adapter(false, null, null);
		}
	}

	private static RuntimeException propagate(Throwable failure) {
		if (failure instanceof Error error) {
			throw error;
		}
		return failure instanceof RuntimeException runtime ? runtime : new IllegalStateException("Lithium rail write notification failed", failure);
	}
}
