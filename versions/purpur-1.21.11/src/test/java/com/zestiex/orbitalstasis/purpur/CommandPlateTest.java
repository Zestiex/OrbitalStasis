package com.zestiex.orbitalstasis.purpur;

import com.zestiex.orbitalstasis.purpur.data.BlockPosKey;
import com.zestiex.orbitalstasis.purpur.data.ChamberRegistry;
import com.zestiex.orbitalstasis.purpur.data.PlateLocationKey;
import com.zestiex.orbitalstasis.purpur.data.PurpurChamberData;
import com.zestiex.orbitalstasis.purpur.data.PurpurCommandPlateData;
import com.zestiex.orbitalstasis.purpur.util.CommandTextUtil;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandPlateTest {
	@Test
	void parsesQuotedAndUnquotedNamesAndStripsLeadingSlashes() {
		CommandTextUtil.NameAndCommand unquoted = CommandTextUtil.parseNameAndCommand(
				new String[]{"base", "/tp", "@p", "0", "64", "0"},
				0
		);
		assertNotNull(unquoted);
		assertEquals("base", unquoted.name());
		assertEquals("tp @p 0 64 0", unquoted.command());

		CommandTextUtil.NameAndCommand quoted = CommandTextUtil.parseNameAndCommand(
				new String[]{"\"Spawn", "Warp\"", "\"///say", "hello", "world\""},
				0
		);
		assertNotNull(quoted);
		assertEquals("Spawn Warp", quoted.name());
		assertEquals("say hello world", quoted.command());

		assertNull(CommandTextUtil.parseNameAndCommand(new String[]{"\"unclosed", "say", "hi"}, 0));
		assertNull(CommandTextUtil.parseNameAndCommand(new String[]{"base", "/"}, 0));
		assertEquals("Spawn Warp", CommandTextUtil.parseSingleName(new String[]{"\"Spawn", "Warp\""}, 0));
		assertEquals("\"Spawn Warp\"", CommandTextUtil.formatSuggestion("Spawn Warp"));
	}

	@Test
	void registrySupportsCommandPlateCrudAndCleansUpOnPlateRemoval() {
		ChamberRegistry registry = new ChamberRegistry();
		PlateLocationKey plateA = new PlateLocationKey("minecraft:overworld", new BlockPosKey(10, 64, -20));
		PlateLocationKey plateB = new PlateLocationKey("minecraft:the_nether", new BlockPosKey(4, 90, 8));

		registry.addCommandPlate(new PurpurCommandPlateData(
				"Alpha", "minecraft:overworld", "world", plateA.pos(), "say alpha"
		));
		registry.addCommandPlate(new PurpurCommandPlateData(
				"beta", "minecraft:the_nether", "world_nether", plateB.pos(), "say beta"
		));

		assertTrue(registry.isDirty());
		assertTrue(registry.hasCommandPlateAt(plateA));
		assertNotNull(registry.getCommandPlateByName("ALPHA"));

		PurpurCommandPlateData edited = registry.editCommandPlate("alpha", "say updated");
		assertNotNull(edited);
		assertEquals("Alpha", edited.name());
		assertEquals("say updated", registry.getCommandPlateAt(plateA).command());

		List<PurpurCommandPlateData> listed = registry.getCommandPlatesView();
		assertEquals(2, listed.size());
		assertEquals("Alpha", listed.get(0).name());
		assertEquals("beta", listed.get(1).name());

		UUID chamberId = UUID.randomUUID();
		registry.putChamber(chamberId, new PurpurChamberData(
				"minecraft:overworld", "world", plateA.pos(), UUID.randomUUID()
		));
		assertEquals(1, registry.removeAllAtPlate(plateA));
		assertFalse(registry.hasCommandPlateAt(plateA));
		assertNull(registry.getCommandPlateByName("alpha"));

		assertNotNull(registry.removeCommandPlateByName("BETA"));
		assertFalse(registry.hasCommandPlateAt(plateB));
		assertTrue(registry.getCommandPlatesView().isEmpty());
	}

	@Test
	void yamlRoundTripsCommandPlatesAndLoadsLegacyYamlCleanly() {
		ChamberRegistry original = new ChamberRegistry();
		PlateLocationKey plate = new PlateLocationKey("minecraft:the_end", new BlockPosKey(0, 65, 128));
		original.addCommandPlate(new PurpurCommandPlateData(
				"EndGate", "minecraft:the_end", "world_the_end", plate.pos(), "say recalled"
		));

		String yaml = original.saveToString();
		ChamberRegistry reloaded = ChamberRegistry.loadFromString(yaml);
		assertFalse(reloaded.isDirty());

		PurpurCommandPlateData loadedPlate = reloaded.getCommandPlateByName("endgate");
		assertNotNull(loadedPlate);
		assertEquals("EndGate", loadedPlate.name());
		assertEquals("minecraft:the_end", loadedPlate.worldKey());
		assertEquals("world_the_end", loadedPlate.worldName());
		assertEquals(plate.pos(), loadedPlate.platePos());
		assertEquals("say recalled", loadedPlate.command());

		String legacyYaml = """
				chambers: {}
				pending_unlocks: []
				""";
		ChamberRegistry legacy = ChamberRegistry.loadFromString(legacyYaml);
		assertFalse(legacy.isDirty());
		assertTrue(legacy.getCommandPlatesView().isEmpty());
	}
}
