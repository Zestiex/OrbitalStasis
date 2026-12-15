package com.zestiex.orbitalstasis.purpur.util;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Locale;

/**
 * Shared normalization, argument parsing, and tab-suggestion helpers for special command plate
 * bond names and commands on Purpur/Paper.
 */
public final class CommandTextUtil {
	private CommandTextUtil() {
	}

	/**
	 * Normalizes a bond name by trimming whitespace and unwrapping one outer pair of quotes if
	 * present. Returns {@code null} if the resulting name is blank.
	 */
	public static @Nullable String normalizeBondName(@Nullable String raw) {
		if (raw == null) {
			return null;
		}
		String normalized = unwrapOuterQuotes(raw.trim()).trim();
		return normalized.isEmpty() ? null : normalized;
	}

	/**
	 * Normalizes a command string by trimming whitespace, unwrapping one outer pair of quotes if
	 * present, and stripping any leading {@code /} prefixes. Returns {@code null} if blank.
	 */
	public static @Nullable String normalizeCommand(@Nullable String raw) {
		if (raw == null) {
			return null;
		}
		String normalized = unwrapOuterQuotes(raw.trim()).trim();
		int start = 0;
		while (start < normalized.length() && normalized.charAt(start) == '/') {
			start++;
		}
		normalized = normalized.substring(start).trim();
		return normalized.isEmpty() ? null : normalized;
	}

	public static String nameKey(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	public static String formatSuggestion(String name) {
		for (int i = 0; i < name.length(); i++) {
			if (Character.isWhitespace(name.charAt(i))) {
				return "\"" + name + "\"";
			}
		}
		return name;
	}

	/**
	 * Parses {@code <name> <command>} from Bukkit command arguments starting at {@code startIndex},
	 * supporting either unquoted single-word names or {@code "quoted multi-word"} names.
	 */
	public static @Nullable NameAndCommand parseNameAndCommand(String[] args, int startIndex) {
		if (args == null || startIndex >= args.length) {
			return null;
		}
		String joined = String.join(" ", Arrays.copyOfRange(args, startIndex, args.length)).trim();
		if (joined.isEmpty()) {
			return null;
		}

		String rawName;
		String rawCommand;
		if (joined.startsWith("\"")) {
			int closingQuote = joined.indexOf('"', 1);
			if (closingQuote < 0) {
				return null;
			}
			rawName = joined.substring(1, closingQuote);
			rawCommand = joined.substring(closingQuote + 1);
		} else {
			int split = -1;
			for (int i = 0; i < joined.length(); i++) {
				if (Character.isWhitespace(joined.charAt(i))) {
					split = i;
					break;
				}
			}
			if (split < 0) {
				return null;
			}
			rawName = joined.substring(0, split);
			rawCommand = joined.substring(split + 1);
		}

		String name = normalizeBondName(rawName);
		String command = normalizeCommand(rawCommand);
		if (name == null || command == null) {
			return null;
		}
		return new NameAndCommand(name, command);
	}

	/**
	 * Parses a single bond name from Bukkit command arguments starting at {@code startIndex}.
	 */
	public static @Nullable String parseSingleName(String[] args, int startIndex) {
		if (args == null || startIndex >= args.length) {
			return null;
		}
		String joined = String.join(" ", Arrays.copyOfRange(args, startIndex, args.length));
		return normalizeBondName(joined);
	}

	private static String unwrapOuterQuotes(String value) {
		if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
			return value.substring(1, value.length() - 1);
		}
		return value;
	}

	public record NameAndCommand(String name, String command) {
	}
}
