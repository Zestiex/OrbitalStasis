package com.zestiex.orbitalstasis.purpur;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginMetadataTest {
	@Test
	void pluginYmlDeclaresValidPurpurEntrypointAndApiVersion() throws IOException {
		try (InputStream in = PluginMetadataTest.class.getResourceAsStream("/plugin.yml")) {
			assertNotNull(in, "Missing plugin.yml on classpath");
			try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				YamlConfiguration yaml = YamlConfiguration.loadConfiguration(reader);
				assertEquals("OrbitalStasis", yaml.getString("name"));
				assertEquals(OrbitalStasisPlugin.class.getName(), yaml.getString("main"));
				assertEquals("1.21", yaml.getString("api-version"));
				String version = yaml.getString("version");
				assertNotNull(version);
				assertTrue(version.contains("+purpur1.21.11"), "Expected Purpur version suffix, got: " + version);
			}
		}
	}
}
