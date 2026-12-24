package RailOptimization.config;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.UnaryOperator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import RailOptimization.RailLogic;

public final class RailOptimizationConfigManager {
	private static final String CONFIG_FILE_NAME = "railoptimization.json";
	private static final Logger LOGGER = LoggerFactory.getLogger("RailOptimization");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Object STATE_LOCK = new Object();
	private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "RailOptimization Config I/O");
		thread.setDaemon(true);
		return thread;
	});

	private static volatile RailOptimizationConfig currentConfig = RailOptimizationConfig.defaults();
	private static volatile long revision;
	private static volatile Path configPath;

	private RailOptimizationConfigManager() {
	}

	public static RailOptimizationConfig current() {
		return currentConfig;
	}

	public static void initialize(Path configDirectory) {
		configPath = Objects.requireNonNull(configDirectory, "configDirectory").resolve(CONFIG_FILE_NAME).toAbsolutePath().normalize();
		Path configPath = getConfigPath();
		RailOptimizationConfig config = RailOptimizationConfig.defaults();
		boolean configExists = Files.exists(configPath);
		if (configExists) {
			try {
				config = readConfig(configPath);
			} catch (IOException | JsonParseException exception) {
				LOGGER.error("Failed to load RailOptimization config from {}; using defaults", configPath, exception);
			}
		}

		synchronized (STATE_LOCK) {
			applyConfig(config);
		}

		if (!configExists) {
			saveAsync(config);
		}
	}

	public static CompletableFuture<Void> setEnabled(boolean enabled) {
		return update(c -> new RailOptimizationConfig(enabled, c.powerLimit(), c.skipNC(), c.skipPP()));
	}

	public static CompletableFuture<Void> setPowerLimit(int powerLimit) {
		return update(c -> new RailOptimizationConfig(c.enabled(), powerLimit, c.skipNC(), c.skipPP()));
	}

	public static CompletableFuture<Void> setSkipNC(boolean skipNC) {
		return update(c -> new RailOptimizationConfig(c.enabled(), c.powerLimit(), skipNC, c.skipPP()));
	}

	public static CompletableFuture<Void> setSkipPP(boolean skipPP) {
		return update(c -> new RailOptimizationConfig(c.enabled(), c.powerLimit(), c.skipNC(), skipPP));
	}

	private static CompletableFuture<Void> update(UnaryOperator<RailOptimizationConfig> change) {
		synchronized (STATE_LOCK) {
			RailOptimizationConfig config = change.apply(currentConfig);
			applyConfig(config);
			return saveAsync(config);
		}
	}

	@SuppressWarnings("null")
	public static CompletableFuture<ReloadResult> reloadAsync() {
		long expectedRevision = revision;
		return CompletableFuture.supplyAsync(() -> {
			Path configPath = getConfigPath();
			try {
				RailOptimizationConfig config;
				if (Files.exists(configPath)) {
					config = readConfig(configPath);
				} else {
					config = RailOptimizationConfig.defaults();
					writeConfig(configPath, config);
				}
				return new ReloadResult(config, expectedRevision);
			} catch (IOException | JsonParseException exception) {
				throw new CompletionException(exception);
			}
		}, IO_EXECUTOR);
	}

	public static boolean applyReloaded(ReloadResult result) {
		synchronized (STATE_LOCK) {
			if (revision != result.expectedRevision()) {
				return false;
			}
			applyConfig(result.config());
			return true;
		}
	}

	public static void flushWrites() {
		try {
			IO_EXECUTOR.submit(() -> {
			}).get();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			LOGGER.error("Interrupted while waiting for RailOptimization config writes", exception);
		} catch (ExecutionException exception) {
			LOGGER.error("Failed while waiting for RailOptimization config writes", exception.getCause());
		}
	}

	private static void applyConfig(RailOptimizationConfig config) {
		currentConfig = config;
		RailLogic.setRailPowerLimit(config.powerLimit());
		RailLogic.setOptimizationEnabled(config.enabled());
		++revision;
	}

	private static CompletableFuture<Void> saveAsync(RailOptimizationConfig config) {
		Path configPath = getConfigPath();
		return CompletableFuture.runAsync(() -> {
			try {
				writeConfig(configPath, config);
			} catch (IOException exception) {
				throw new CompletionException(exception);
			}
		}, IO_EXECUTOR).whenComplete((ignored, throwable) -> {
			if (throwable != null) {
				LOGGER.error("Failed to save RailOptimization config to {}", configPath, throwable);
			}
		});
	}

	private static RailOptimizationConfig readConfig(Path configPath) throws IOException, JsonParseException {
		try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
			JsonElement root = JsonParser.parseReader(reader);
			if (root == null || !root.isJsonObject()) {
				throw new JsonParseException("Config root must be a JSON object");
			}

			JsonObject object = root.getAsJsonObject();
			boolean enabled = readBoolean(object, "enabled", RailOptimizationConfig.DEFAULT_ENABLED);
			int powerLimit = readInteger(object, "powerLimit", RailOptimizationConfig.DEFAULT_POWER_LIMIT);
			boolean skipNC = readBoolean(object, "skipNC", RailOptimizationConfig.DEFAULT_SKIP_NC);
			boolean skipPP = readBoolean(object, "skipPP", RailOptimizationConfig.DEFAULT_SKIP_PP);
			return new RailOptimizationConfig(enabled, powerLimit, skipNC, skipPP);
		}
	}

	private static boolean readBoolean(JsonObject object, String name, boolean defaultValue) {
		JsonElement element = object.get(name);
		if (element == null) {
			return defaultValue;
		}
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
			throw new JsonParseException(name + " must be a boolean");
		}
		return element.getAsBoolean();
	}

	private static int readInteger(JsonObject object, String name, int defaultValue) {
		JsonElement element = object.get(name);
		if (element == null) {
			return defaultValue;
		}
		if (!element.isJsonPrimitive()) {
			throw new JsonParseException(name + " must be an integer");
		}
		JsonPrimitive primitive = element.getAsJsonPrimitive();
		if (!primitive.isNumber()) {
			throw new JsonParseException(name + " must be an integer");
		}
		try {
			return new BigDecimal(primitive.getAsString()).intValueExact();
		} catch (ArithmeticException | NumberFormatException exception) {
			throw new JsonParseException(name + " must be an integer", exception);
		}
	}

	private static void writeConfig(Path configPath, RailOptimizationConfig config) throws IOException {
		Path configDirectory = configPath.getParent();
		Files.createDirectories(configDirectory);
		Path temporaryPath = Files.createTempFile(configDirectory, "railoptimization-", ".tmp");
		boolean moved = false;
		try {
			JsonObject object = new JsonObject();
			object.addProperty("enabled", config.enabled());
			object.addProperty("powerLimit", config.powerLimit());
			object.addProperty("skipNC", config.skipNC());
			object.addProperty("skipPP", config.skipPP());
			try (BufferedWriter writer = Files.newBufferedWriter(temporaryPath, StandardCharsets.UTF_8)) {
				GSON.toJson(object, writer);
				writer.write('\n');
			}

			try {
				Files.move(temporaryPath, configPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException exception) {
				Files.move(temporaryPath, configPath, StandardCopyOption.REPLACE_EXISTING);
			}
			moved = true;
		} finally {
			if (!moved) {
				Files.deleteIfExists(temporaryPath);
			}
		}
	}

	private static Path getConfigPath() {
		Path path = configPath;
		if (path == null) {
			throw new IllegalStateException("RailOptimization config manager is not initialized");
		}
		return path;
	}

	public record ReloadResult(RailOptimizationConfig config, long expectedRevision) {
	}
}
