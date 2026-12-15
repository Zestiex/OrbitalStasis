package com.zestiex.orbitalstasis.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.zestiex.orbitalstasis.core.ChamberManager;
import com.zestiex.orbitalstasis.data.CommandPlateData;
import com.zestiex.orbitalstasis.data.PlateKey;
import com.zestiex.orbitalstasis.data.StasisSavedData;
import com.zestiex.orbitalstasis.util.CommandTextUtil;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * OP-only {@code /orbitalstasis} command for creating, editing, deleting, and listing named
 * command-executing pressure plates.
 */
public final class OrbitalStasisCommand {
	private static final SuggestionProvider<CommandSourceStack> BOND_NAME_SUGGESTIONS =
			(context, builder) -> {
				StasisSavedData data = StasisSavedData.get(context.getSource().getServer());
				return SharedSuggestionProvider.suggest(
						data.getCommandPlatesView().stream()
								.map(CommandPlateData::name)
								.map(CommandTextUtil::formatSuggestion),
						builder
				);
			};

	private OrbitalStasisCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("orbitalstasis")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("add")
								.then(Commands.argument("name", StringArgumentType.string())
										.then(Commands.argument("command", StringArgumentType.greedyString())
												.executes(OrbitalStasisCommand::executeAdd))))
						.then(Commands.literal("edit")
								.then(Commands.argument("name", StringArgumentType.string())
										.suggests(BOND_NAME_SUGGESTIONS)
										.then(Commands.argument("command", StringArgumentType.greedyString())
												.executes(OrbitalStasisCommand::executeEdit))))
						.then(Commands.literal("delete")
								.then(Commands.argument("name", StringArgumentType.string())
										.suggests(BOND_NAME_SUGGESTIONS)
										.executes(OrbitalStasisCommand::executeDelete)))
						.then(Commands.literal("list")
								.executes(OrbitalStasisCommand::executeList))
						.then(Commands.literal("crouch")
								.executes(OrbitalStasisCommand::executeGetCrouch)
								.then(Commands.argument("enabled", BoolArgumentType.bool())
										.executes(OrbitalStasisCommand::executeSetCrouch)))
		));
	}

	private static int executeAdd(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = player.level();

		String name = CommandTextUtil.normalizeBondName(StringArgumentType.getString(context, "name"));
		if (name == null) {
			source.sendFailure(Component.literal("Bond name cannot be empty."));
			return 0;
		}

		String command = CommandTextUtil.normalizeCommand(StringArgumentType.getString(context, "command"));
		if (command == null) {
			source.sendFailure(Component.literal("Command cannot be empty."));
			return 0;
		}

		BlockPos platePos = ChamberManager.findStandingPressurePlate(level, player);
		if (platePos == null) {
			source.sendFailure(Component.literal("Stand on a pressure plate to bind a command."));
			return 0;
		}

		StasisSavedData data = StasisSavedData.get(source.getServer());
		if (data.getCommandPlateByName(name) != null) {
			source.sendFailure(Component.literal("A special bond named '" + name + "' already exists."));
			return 0;
		}

		PlateKey plateKey = new PlateKey(level.dimension(), platePos);
		CommandPlateData existingAtPlate = data.getCommandPlateAt(plateKey);
		if (existingAtPlate != null) {
			source.sendFailure(Component.literal(
					"This pressure plate is already registered as '" + existingAtPlate.name()
							+ "'. Use /orbitalstasis edit or /orbitalstasis delete."
			));
			return 0;
		}

		CommandPlateData created = new CommandPlateData(name, level.dimension(), platePos, command);
		data.addCommandPlate(created);
		source.sendSuccess(() -> Component.literal(
				"Added special pressure plate '" + created.name() + "' at "
						+ formatLocation(created) + " -> /" + created.command()
		), true);
		return 1;
	}

	private static int executeEdit(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = CommandTextUtil.normalizeBondName(StringArgumentType.getString(context, "name"));
		if (name == null) {
			source.sendFailure(Component.literal("Bond name cannot be empty."));
			return 0;
		}

		String command = CommandTextUtil.normalizeCommand(StringArgumentType.getString(context, "command"));
		if (command == null) {
			source.sendFailure(Component.literal("Command cannot be empty."));
			return 0;
		}

		StasisSavedData data = StasisSavedData.get(source.getServer());
		CommandPlateData updated = data.editCommandPlate(name, command);
		if (updated == null) {
			source.sendFailure(Component.literal("No special pressure plate found with name '" + name + "'."));
			return 0;
		}

		source.sendSuccess(() -> Component.literal(
				"Updated '" + updated.name() + "' at " + formatLocation(updated) + " -> /" + updated.command()
		), true);
		return 1;
	}

	private static int executeDelete(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = CommandTextUtil.normalizeBondName(StringArgumentType.getString(context, "name"));
		if (name == null) {
			source.sendFailure(Component.literal("Bond name cannot be empty."));
			return 0;
		}

		StasisSavedData data = StasisSavedData.get(source.getServer());
		CommandPlateData removed = data.removeCommandPlateByName(name);
		if (removed == null) {
			source.sendFailure(Component.literal("No special pressure plate found with name '" + name + "'."));
			return 0;
		}

		source.sendSuccess(() -> Component.literal(
				"Deleted special pressure plate '" + removed.name() + "' at " + formatLocation(removed) + "."
		), true);
		return 1;
	}

	private static int executeList(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		List<CommandPlateData> plates = StasisSavedData.get(source.getServer()).getCommandPlatesView();
		if (plates.isEmpty()) {
			source.sendSuccess(() -> Component.literal("No special command pressure plates are registered."), false);
			return 0;
		}

		source.sendSuccess(() -> Component.literal("Special command pressure plates (" + plates.size() + "):"), false);
		for (CommandPlateData plate : plates) {
			source.sendSuccess(() -> Component.literal(
					"- " + plate.name() + " | " + formatLocation(plate) + " | /" + plate.command()
			), false);
		}
		return plates.size();
	}

	private static int executeGetCrouch(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		boolean enabled = StasisSavedData.get(source.getServer()).isCrouchToBind();
		source.sendSuccess(() -> Component.literal(
				enabled
						? "Crouch-to-bind is currently enabled (true)."
						: "Crouch-to-bind is currently disabled (false)."
		), false);
		return 1;
	}

	private static int executeSetCrouch(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		boolean enabled = BoolArgumentType.getBool(context, "enabled");
		StasisSavedData.get(source.getServer()).setCrouchToBind(enabled);
		source.sendSuccess(() -> Component.literal(
				enabled
						? "Crouch-to-bind is now enabled (crouching is required to bind fishing rods and goat horns)."
						: "Crouch-to-bind is now disabled (crouching is no longer required to bind fishing rods and goat horns)."
		), true);
		return 1;
	}

	private static String formatLocation(CommandPlateData plate) {
		BlockPos pos = plate.platePos();
		return plate.dimension().identifier() + " (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
	}
}
