package com.zestiex.orbitalstasis.util;

import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * Shared normalization and formatting helpers for special command plate bond names and commands.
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

	private static String unwrapOuterQuotes(String value) {
		if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
			return value.substring(1, value.length() - 1);
		}
		return value;
	}
}
