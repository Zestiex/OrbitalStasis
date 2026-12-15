package com.zestiex.orbitalstasis.purpur;

import com.zestiex.orbitalstasis.purpur.data.BlockPosKey;
import com.zestiex.orbitalstasis.purpur.data.ChamberRegistry;
import com.zestiex.orbitalstasis.purpur.data.PlateLocationKey;
import com.zestiex.orbitalstasis.purpur.data.PurpurChamberData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChamberRegistryTest {
	@Test
	void yamlRoundTripsChambersAndPendingUnlocksAcrossDimensions() {
		ChamberRegistry original = new ChamberRegistry();
		UUID overworldId = UUID.randomUUID();
		UUID netherId = UUID.randomUUID();
		UUID endId = UUID.randomUUID();
		UUID ownerA = UUID.randomUUID();
		UUID ownerB = UUID.randomUUID();

		original.putChamber(overworldId, new PurpurChamberData("minecraft:overworld", "world", new BlockPosKey(128, 64, -256), ownerA));
		original.putChamber(netherId, new PurpurChamberData("minecraft:the_nether", "world_nether", new BlockPosKey(-32, 120, 48), ownerB));
		original.putChamber(endId, new PurpurChamberData("minecraft:the_end", "world_the_end", new BlockPosKey(0, 70, 1024), ownerA));

		PlateLocationKey pendingPlate = new PlateLocationKey("minecraft:the_nether", new BlockPosKey(19, 80, -17));
		original.markPendingUnlock(pendingPlate);

		String yaml = original.saveToString();
		ChamberRegistry decoded = ChamberRegistry.loadFromString(yaml);

		assertEquals(3, decoded.getChambersView().size());
		assertEquals(new BlockPosKey(128, 64, -256), decoded.getChamber(overworldId).platePos());
		assertEquals("minecraft:the_nether", decoded.getChamber(netherId).worldKey());
		assertEquals(ownerA, decoded.getChamber(endId).ownerUuid());

		assertTrue(decoded.isPlateLocked(new PlateLocationKey("minecraft:overworld", new BlockPosKey(128, 64, -256))));
		assertTrue(decoded.isPlateLocked(new PlateLocationKey("minecraft:the_nether", new BlockPosKey(-32, 120, 48))));
		assertTrue(decoded.isPlateLocked(new PlateLocationKey("minecraft:the_end", new BlockPosKey(0, 70, 1024))));
		assertEquals(1, decoded.pendingUnlockCount());

		List<BlockPosKey> unlocked = decoded.consumePendingUnlocksInChunk(
				"minecraft:the_nether",
				pendingPlate.pos().chunkX(),
				pendingPlate.pos().chunkZ()
		);
		assertEquals(List.of(pendingPlate.pos()), unlocked);
		assertEquals(0, decoded.pendingUnlockCount());
	}

	@Test
	void multipleItemsBoundToSamePlateKeepPlateLockedUntilAllRemoved() {
		ChamberRegistry registry = new ChamberRegistry();
		PlateLocationKey plate = new PlateLocationKey("minecraft:overworld", new BlockPosKey(10, 65, 20));
		UUID firstId = UUID.randomUUID();
		UUID secondId = UUID.randomUUID();
		UUID owner = UUID.randomUUID();

		registry.putChamber(firstId, new PurpurChamberData("minecraft:overworld", "world", plate.pos(), owner));
		registry.putChamber(secondId, new PurpurChamberData("minecraft:overworld", "world", plate.pos(), owner));
		assertTrue(registry.isDirty());
		assertTrue(registry.isPlateLocked(plate));
		assertTrue(registry.hasChamber(firstId));
		assertTrue(registry.hasChamber(secondId));
		assertFalse(registry.hasChamber(null));

		PurpurChamberData removedFirst = registry.removeChamber(firstId);
		assertNotNull(removedFirst);
		assertFalse(registry.hasChamber(firstId));
		assertTrue(registry.hasChamber(secondId));
		assertTrue(registry.isPlateLocked(plate));

		PurpurChamberData removedSecond = registry.removeChamber(secondId);
		assertNotNull(removedSecond);
		assertFalse(registry.hasChamber(secondId));
		assertFalse(registry.isPlateLocked(plate));
		assertNull(registry.getChamber(firstId));
		assertNull(registry.getChamber(secondId));
	}

	@Test
	void removeAllAtPlateClearsEveryBindingAndPendingUnlock() {
		ChamberRegistry registry = new ChamberRegistry();
		PlateLocationKey plate = new PlateLocationKey("minecraft:overworld", new BlockPosKey(-500, 72, 900));
		UUID firstId = UUID.randomUUID();
		UUID secondId = UUID.randomUUID();

		registry.putChamber(firstId, new PurpurChamberData("minecraft:overworld", "world", plate.pos(), UUID.randomUUID()));
		registry.putChamber(secondId, new PurpurChamberData("minecraft:overworld", "world", plate.pos(), UUID.randomUUID()));

		int removed = registry.removeAllAtPlate(plate);
		assertEquals(2, removed);
		assertFalse(registry.hasChamber(firstId));
		assertFalse(registry.hasChamber(secondId));
		assertFalse(registry.isPlateLocked(plate));
		assertTrue(registry.getChambersView().isEmpty());
	}

	@Test
	void crouchToBindDefaultsToTrueAndPersistsAcrossYamlRoundTrip() {
		ChamberRegistry registry = new ChamberRegistry();
		assertTrue(registry.isCrouchToBind());

		registry.setCrouchToBind(false);
		assertFalse(registry.isCrouchToBind());
		assertTrue(registry.isDirty());

		String disabledYaml = registry.saveToString();
		ChamberRegistry decodedDisabled = ChamberRegistry.loadFromString(disabledYaml);
		assertFalse(decodedDisabled.isCrouchToBind());

		decodedDisabled.setCrouchToBind(true);
		String enabledYaml = decodedDisabled.saveToString();
		ChamberRegistry decodedEnabled = ChamberRegistry.loadFromString(enabledYaml);
		assertTrue(decodedEnabled.isCrouchToBind());

		String legacyYaml = disabledYaml.replace("crouch_to_bind: false", "");
		ChamberRegistry legacyDecoded = ChamberRegistry.loadFromString(legacyYaml);
		assertTrue(legacyDecoded.isCrouchToBind());
	}
}
