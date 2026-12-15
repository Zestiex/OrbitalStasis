package com.zestiex.orbitalstasis.purpur.command;

import com.zestiex.orbitalstasis.purpur.core.PurpurChamberManager;
import com.zestiex.orbitalstasis.purpur.data.BlockPosKey;
import com.zestiex.orbitalstasis.purpur.data.ChamberRegistry;
import com.zestiex.orbitalstasis.purpur.data.PlateLocationKey;
import com.zestiex.orbitalstasis.purpur.data.PurpurCommandPlateData;
import com.zestiex.orbitalstasis.purpur.util.CommandTextUtil;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OP-only {@code /orbitalstasis} command on Purpur/Paper for creating, editing, deleting, and
 * listing named command-executing pressure plates.
 */
public final class OrbitalStasisCommand implements CommandExecutor, TabCompleter {
	private static final String ADMIN_PERMISSION = "orbitalstasis.admin";
	private static final List<String> SUBCOMMANDS = List.of("add", "edit", "delete", "list", "crouch");

	private final PurpurChamberManager manager;

	public OrbitalStasisCommand(PurpurChamberManager manager) {
		this.manager = manager;
	}

	@Override
	public boolean onCommand(
			@NotNull CommandSender sender,
			@NotNull Command command,
			@NotNull String label,
			@NotNull String @NotNull [] args
	) {
		if (!sender.hasPermission(ADMIN_PERMISSION)) {
			sender.sendMessage("You do not have permission to use /orbitalstasis.");
			return true;
		}
		if (args.length == 0) {
			sendUsage(sender);
			return true;
		}

		String subcommand = args[0].toLowerCase(Locale.ROOT);
		switch (subcommand) {
			case "add" -> handleAdd(sender, args);
			case "edit" -> handleEdit(sender, args);
			case "delete" -> handleDelete(sender, args);
			case "list" -> handleList(sender);
			case "crouch" -> handleCrouch(sender, args);
			default -> sendUsage(sender);
		}
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(
			@NotNull CommandSender sender,
			@NotNull Command command,
			@NotNull String alias,
			@NotNull String @NotNull [] args
	) {
		if (!sender.hasPermission(ADMIN_PERMISSION)) {
			return List.of();
		}
		if (args.length == 1) {
			String prefix = args[0].toLowerCase(Locale.ROOT);
			List<String> matches = new ArrayList<>();
			for (String sub : SUBCOMMANDS) {
				if (sub.startsWith(prefix)) {
					matches.add(sub);
				}
			}
			return matches;
		}
		if (args.length == 2) {
			String sub = args[0].toLowerCase(Locale.ROOT);
			if ("edit".equals(sub) || "delete".equals(sub)) {
				String prefix = args[1].toLowerCase(Locale.ROOT);
				List<String> matches = new ArrayList<>();
				for (PurpurCommandPlateData plate : this.manager.getRegistry().getCommandPlatesView()) {
					String suggestion = CommandTextUtil.formatSuggestion(plate.name());
					if (suggestion.toLowerCase(Locale.ROOT).startsWith(prefix)
							|| plate.name().toLowerCase(Locale.ROOT).startsWith(prefix)) {
						matches.add(suggestion);
					}
				}
				return matches;
			}
			if ("crouch".equals(sub)) {
				String prefix = args[1].toLowerCase(Locale.ROOT);
				List<String> matches = new ArrayList<>();
				for (String option : List.of("true", "false")) {
					if (option.startsWith(prefix)) {
						matches.add(option);
					}
				}
				return matches;
			}
		}
		return List.of();
	}

	private void handleAdd(CommandSender sender, String[] args) {
		if (!(sender instanceof Player player)) {
			sender.sendMessage("Only players standing on a pressure plate can run /orbitalstasis add.");
			return;
		}
		CommandTextUtil.NameAndCommand parsed = CommandTextUtil.parseNameAndCommand(args, 1);
		if (parsed == null) {
			sender.sendMessage("Usage: /orbitalstasis add <name> <command>");
			return;
		}

		Block plateBlock = this.manager.findStandingPressurePlate(player);
		if (plateBlock == null) {
			sender.sendMessage("Stand on a pressure plate to bind a command.");
			return;
		}

		ChamberRegistry registry = this.manager.getRegistry();
		if (registry.getCommandPlateByName(parsed.name()) != null) {
			sender.sendMessage("A special bond named '" + parsed.name() + "' already exists.");
			return;
		}

		BlockPosKey posKey = BlockPosKey.of(plateBlock);
		PlateLocationKey plateKey = new PlateLocationKey(plateBlock.getWorld().getKey().toString(), posKey);
		PurpurCommandPlateData existingAtPlate = registry.getCommandPlateAt(plateKey);
		if (existingAtPlate != null) {
			sender.sendMessage(
					"This pressure plate is already registered as '" + existingAtPlate.name()
							+ "'. Use /orbitalstasis edit or /orbitalstasis delete."
			);
			return;
		}

		PurpurCommandPlateData created = new PurpurCommandPlateData(
				parsed.name(),
				plateBlock.getWorld().getKey().toString(),
				plateBlock.getWorld().getName(),
				posKey,
				parsed.command()
		);
		registry.addCommandPlate(created);
		this.manager.saveIfDirty();
		sender.sendMessage(
				"Added special pressure plate '" + created.name() + "' at "
						+ formatLocation(created) + " -> /" + created.command()
		);
	}

	private void handleEdit(CommandSender sender, String[] args) {
		CommandTextUtil.NameAndCommand parsed = CommandTextUtil.parseNameAndCommand(args, 1);
		if (parsed == null) {
			sender.sendMessage("Usage: /orbitalstasis edit <name> <command>");
			return;
		}

		PurpurCommandPlateData updated = this.manager.getRegistry().editCommandPlate(parsed.name(), parsed.command());
		if (updated == null) {
			sender.sendMessage("No special pressure plate found with name '" + parsed.name() + "'.");
			return;
		}

		this.manager.saveIfDirty();
		sender.sendMessage(
				"Updated '" + updated.name() + "' at " + formatLocation(updated) + " -> /" + updated.command()
		);
	}

	private void handleDelete(CommandSender sender, String[] args) {
		String name = CommandTextUtil.parseSingleName(args, 1);
		if (name == null) {
			sender.sendMessage("Usage: /orbitalstasis delete <name>");
			return;
		}

		PurpurCommandPlateData removed = this.manager.getRegistry().removeCommandPlateByName(name);
		if (removed == null) {
			sender.sendMessage("No special pressure plate found with name '" + name + "'.");
			return;
		}

		this.manager.saveIfDirty();
		sender.sendMessage(
				"Deleted special pressure plate '" + removed.name() + "' at " + formatLocation(removed) + "."
		);
	}

	private void handleList(CommandSender sender) {
		List<PurpurCommandPlateData> plates = this.manager.getRegistry().getCommandPlatesView();
		if (plates.isEmpty()) {
			sender.sendMessage("No special command pressure plates are registered.");
			return;
		}

		sender.sendMessage("Special command pressure plates (" + plates.size() + "):");
		for (PurpurCommandPlateData plate : plates) {
			sender.sendMessage("- " + plate.name() + " | " + formatLocation(plate) + " | /" + plate.command());
		}
	}

	private void handleCrouch(CommandSender sender, String[] args) {
		if (args.length == 1) {
			boolean enabled = this.manager.getRegistry().isCrouchToBind();
			sender.sendMessage(
					enabled
							? "Crouch-to-bind is currently enabled (true)."
							: "Crouch-to-bind is currently disabled (false)."
			);
			return;
		}
		if (args.length != 2) {
			sender.sendMessage("Usage: /orbitalstasis crouch [true|false]");
			return;
		}
		String raw = args[1].toLowerCase(Locale.ROOT);
		if (!"true".equals(raw) && !"false".equals(raw)) {
			sender.sendMessage("Usage: /orbitalstasis crouch [true|false]");
			return;
		}
		boolean enabled = Boolean.parseBoolean(raw);
		this.manager.getRegistry().setCrouchToBind(enabled);
		this.manager.saveIfDirty();
		sender.sendMessage(
				enabled
						? "Crouch-to-bind is now enabled (crouching is required to bind fishing rods and goat horns)."
						: "Crouch-to-bind is now disabled (crouching is no longer required to bind fishing rods and goat horns)."
		);
	}

	private static void sendUsage(CommandSender sender) {
		sender.sendMessage("Usage: /orbitalstasis <add <name> <command> | edit <name> <command> | delete <name> | list | crouch [true|false]>");
	}

	private static String formatLocation(PurpurCommandPlateData plate) {
		String worldLabel = plate.worldName().isEmpty() ? plate.worldKey() : plate.worldName();
		BlockPosKey pos = plate.platePos();
		return worldLabel + " (" + pos.x() + ", " + pos.y() + ", " + pos.z() + ")";
	}
}
