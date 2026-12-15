package com.zestiex.orbitalstasis;

import com.mojang.serialization.DataResult;
import com.zestiex.orbitalstasis.data.ChamberData;
import com.zestiex.orbitalstasis.data.PlateKey;
import com.zestiex.orbitalstasis.data.StasisSavedData;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StasisSavedDataTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void codecRoundTripsChambersAndPendingUnlocksAcrossDimensions() {
		StasisSavedData original = new StasisSavedData();
		UUID overworldChamberId = UUID.randomUUID();
		UUID netherChamberId = UUID.randomUUID();
		UUID endChamberId = UUID.randomUUID();
		UUID ownerA = UUID.randomUUID();
		UUID ownerB = UUID.randomUUID();

		original.putChamber(overworldChamberId, new ChamberData(Level.OVERWORLD, new BlockPos(128, 64, -256), ownerA));
		original.putChamber(netherChamberId, new ChamberData(Level.NETHER, new BlockPos(-32, 120, 48), ownerB));
		original.putChamber(endChamberId, new ChamberData(Level.END, new BlockPos(0, 70, 1024), ownerA));

		PlateKey pendingPlate = new PlateKey(Level.NETHER, new BlockPos(19, 80, -17));
		original.markPendingUnlock(pendingPlate);

		DataResult<Tag> encoded = StasisSavedData.CODEC.encodeStart(NbtOps.INSTANCE, original);
		Tag tag = encoded.getOrThrow();

		StasisSavedData decoded = StasisSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
		assertEquals(3, decoded.getChambersView().size());
		assertEquals(new BlockPos(128, 64, -256), decoded.getChamber(overworldChamberId).platePos());
		assertEquals(Level.NETHER, decoded.getChamber(netherChamberId).dimension());
		assertEquals(ownerA, decoded.getChamber(endChamberId).ownerUuid());

		assertTrue(decoded.isPlateLocked(new PlateKey(Level.OVERWORLD, new BlockPos(128, 64, -256))));
		assertTrue(decoded.isPlateLocked(new PlateKey(Level.NETHER, new BlockPos(-32, 120, 48))));
		assertTrue(decoded.isPlateLocked(new PlateKey(Level.END, new BlockPos(0, 70, 1024))));
		assertEquals(1, decoded.pendingUnlockCount());

		List<BlockPos> unlocked = decoded.consumePendingUnlocksInChunk(Level.NETHER, ChunkPos.containing(pendingPlate.pos()));
		assertEquals(List.of(pendingPlate.pos()), unlocked);
		assertEquals(0, decoded.pendingUnlockCount());
	}

	@Test
	void multipleRodsBoundToSamePlateKeepPlateLockedUntilAllRemoved() {
		StasisSavedData data = new StasisSavedData();
		PlateKey plate = new PlateKey(Level.OVERWORLD, new BlockPos(10, 65, 20));
		UUID firstId = UUID.randomUUID();
		UUID secondId = UUID.randomUUID();
		UUID owner = UUID.randomUUID();

		data.putChamber(firstId, new ChamberData(Level.OVERWORLD, plate.pos(), owner));
		data.putChamber(secondId, new ChamberData(Level.OVERWORLD, plate.pos(), owner));
		assertTrue(data.isDirty());
		assertTrue(data.isPlateLocked(plate));
		assertTrue(data.hasChamber(firstId));
		assertTrue(data.hasChamber(secondId));
		assertFalse(data.hasChamber(null));

		ChamberData removedFirst = data.removeChamber(firstId);
		assertNotNull(removedFirst);
		assertFalse(data.hasChamber(firstId));
		assertTrue(data.hasChamber(secondId));
		assertTrue(data.isPlateLocked(plate));

		ChamberData removedSecond = data.removeChamber(secondId);
		assertNotNull(removedSecond);
		assertFalse(data.hasChamber(secondId));
		assertFalse(data.isPlateLocked(plate));
		assertNull(data.getChamber(firstId));
		assertNull(data.getChamber(secondId));
	}

	@Test
	void removeAllAtPlateClearsEveryBindingAndPendingUnlock() {
		StasisSavedData data = new StasisSavedData();
		PlateKey plate = new PlateKey(Level.OVERWORLD, new BlockPos(-500, 72, 900));
		UUID firstId = UUID.randomUUID();
		UUID secondId = UUID.randomUUID();

		data.putChamber(firstId, new ChamberData(Level.OVERWORLD, plate.pos(), UUID.randomUUID()));
		data.putChamber(secondId, new ChamberData(Level.OVERWORLD, plate.pos(), UUID.randomUUID()));

		int removed = data.removeAllAtPlate(plate);
		assertEquals(2, removed);
		assertFalse(data.hasChamber(firstId));
		assertFalse(data.hasChamber(secondId));
		assertFalse(data.isPlateLocked(plate));
		assertTrue(data.getChambersView().isEmpty());
	}

	@Test
	void crouchToBindDefaultsToTrueAndPersistsAcrossCodecRoundTrip() {
		StasisSavedData data = new StasisSavedData();
		assertTrue(data.isCrouchToBind());

		data.setCrouchToBind(false);
		assertFalse(data.isCrouchToBind());
		assertTrue(data.isDirty());

		CompoundTag disabledTag = (CompoundTag) StasisSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		StasisSavedData decodedDisabled = StasisSavedData.CODEC.parse(NbtOps.INSTANCE, disabledTag).getOrThrow();
		assertFalse(decodedDisabled.isCrouchToBind());

		decodedDisabled.setCrouchToBind(true);
		CompoundTag enabledTag = (CompoundTag) StasisSavedData.CODEC.encodeStart(NbtOps.INSTANCE, decodedDisabled).getOrThrow();
		StasisSavedData decodedEnabled = StasisSavedData.CODEC.parse(NbtOps.INSTANCE, enabledTag).getOrThrow();
		assertTrue(decodedEnabled.isCrouchToBind());

		CompoundTag legacyTag = disabledTag.copy();
		legacyTag.remove("crouch_to_bind");
		StasisSavedData legacyDecoded = StasisSavedData.CODEC.parse(NbtOps.INSTANCE, legacyTag).getOrThrow();
		assertTrue(legacyDecoded.isCrouchToBind());
	}
}
