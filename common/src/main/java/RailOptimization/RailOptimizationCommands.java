package RailOptimization;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

import RailOptimization.config.RailOptimizationConfigManager;

public final class RailOptimizationCommands {
	private RailOptimizationCommands() {
	}

	@SuppressWarnings("null")
	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		var admin = Commands.<CommandSourceStack>hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_ADMIN));
		dispatcher.register(Commands.literal("railoptimization")
				.executes(context -> sendStatus(context.getSource()))
				.then(Commands.literal("on")
						.requires(admin)
						.executes(context -> setEnabled(context.getSource(), true)))
				.then(Commands.literal("off")
						.requires(admin)
						.executes(context -> setEnabled(context.getSource(), false)))
				.then(Commands.literal("powerLimit")
						.requires(admin)
						.then(Commands.argument("value", IntegerArgument.integer())
								.executes(context -> setPowerLimit(context.getSource(), IntegerArgument.getInteger(context, "value")))))
				.then(Commands.literal("experiment")
						.requires(admin)
						.executes(context -> sendStatus(context.getSource()))
						.then(toggle("skipNC", RailOptimizationConfigManager::setSkipNC))
						.then(toggle("skipPP", RailOptimizationConfigManager::setSkipPP)))
				.then(Commands.literal("reload")
						.requires(admin)
						.executes(context -> reloadConfig(context.getSource()))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> toggle(String name, Consumer<Boolean> setter) {
		return Commands.literal(name)
				.executes(context -> sendStatus(context.getSource()))
				.then(Commands.literal("on").executes(context -> {
					setter.accept(true);
					return sendStatus(context.getSource());
				}))
				.then(Commands.literal("off").executes(context -> {
					setter.accept(false);
					return sendStatus(context.getSource());
				}));
	}

	private static int setEnabled(CommandSourceStack source, boolean enabled) {
		RailOptimizationConfigManager.setEnabled(enabled);
		return sendStatus(source);
	}

	private static int setPowerLimit(CommandSourceStack source, int powerLimit) {
		RailOptimizationConfigManager.setPowerLimit(powerLimit);
		return sendStatus(source);
	}

	private static int reloadConfig(CommandSourceStack source) {
		RailOptimizationConfigManager.reloadAsync().whenComplete((result, throwable) -> source.getServer().execute(() -> {
			if (throwable != null) {
				source.sendFailure(Component.literal("Failed to reload RailOptimization config: " + errorMessage(throwable)));
			} else if (!RailOptimizationConfigManager.applyReloaded(result)) {
				source.sendFailure(Component.literal("RailOptimization config reload was ignored because a newer setting was applied"));
			} else {
				sendStatus(source);
			}
		}));
		return 1;
	}

	private static String errorMessage(Throwable throwable) {
		Throwable cause = throwable;
		while (cause.getCause() != null) {
			cause = cause.getCause();
		}
		String message = cause.getMessage();
		return message != null ? message : cause.getClass().getSimpleName();
	}

	private static int sendStatus(CommandSourceStack source) {
		source.sendSuccess(() -> {
			var config = RailOptimizationConfigManager.current();
			return Component.literal("RailOptimization is " + (config.enabled() ? "on" : "off") + "; powerLimit=" + config.powerLimit()
					+ "; skipNC=" + (config.skipNC() ? "on" : "off") + "; skipPP=" + (config.skipPP() ? "on" : "off"));
		}, false);
		return 1;
	}
}
