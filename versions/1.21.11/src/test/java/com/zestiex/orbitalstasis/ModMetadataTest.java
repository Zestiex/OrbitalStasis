package com.zestiex.orbitalstasis;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModMetadataTest {
	@Test
	void fabricModJsonSupportsBothSingleplayerAndDedicatedServers() throws IOException {
		JsonObject root = readJsonResource("/fabric.mod.json");

		assertEquals("*", root.get("environment").getAsString());

		JsonObject entrypoints = root.getAsJsonObject("entrypoints");
		assertNotNull(entrypoints);
		assertFalse(entrypoints.has("server"), "Should use 'main' entrypoint so Singleplayer integrated servers also load");

		JsonArray mainEntrypoints = entrypoints.getAsJsonArray("main");
		assertNotNull(mainEntrypoints);
		assertTrue(containsString(mainEntrypoints, OrbitalStasisMod.class.getName()));

		JsonObject depends = root.getAsJsonObject("depends");
		assertNotNull(depends);
		assertEquals("~1.21.11", depends.get("minecraft").getAsString());
		assertEquals(">=21", depends.get("java").getAsString());
	}

	@Test
	void mixinsApplyInBothIntegratedAndDedicatedServers() throws IOException {
		JsonObject root = readJsonResource("/orbital_stasis.mixins.json");

		assertEquals("JAVA_21", root.get("compatibilityLevel").getAsString());
		assertFalse(root.has("server"), "Mixins must live under 'mixins' rather than 'server' so Singleplayer works");

		JsonArray mixins = root.getAsJsonArray("mixins");
		assertNotNull(mixins);
		assertEquals(9, mixins.size());
		assertTrue(containsString(mixins, "BasePressurePlateBlockMixin"));
		assertTrue(containsString(mixins, "WeightedPressurePlateBlockMixin"));
		assertTrue(containsString(mixins, "FishingRodItemMixin"));
		assertTrue(containsString(mixins, "InstrumentItemMixin"));
	}

	private static JsonObject readJsonResource(String path) throws IOException {
		try (InputStream in = ModMetadataTest.class.getResourceAsStream(path)) {
			assertNotNull(in, "Missing resource on classpath: " + path);
			try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				return JsonParser.parseReader(reader).getAsJsonObject();
			}
		}
	}

	private static boolean containsString(JsonArray array, String value) {
		for (int i = 0; i < array.size(); i++) {
			if (value.equals(array.get(i).getAsString())) {
				return true;
			}
		}
		return false;
	}
}
