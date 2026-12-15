package com.zestiex.orbitalstasis;

import com.mojang.serialization.DataResult;
import com.zestiex.orbitalstasis.data.ChamberData;
import com.zestiex.orbitalstasis.data.CommandPlateData;
import com.zestiex.orbitalstasis.data.PlateKey;
import com.zestiex.orbitalstasis.data.StasisSavedData;
import com.zestiex.orbitalstasis.util.CommandTextUtil;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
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

class CommandPlateTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void normalizesNamesAndCommandsWithOptionalQuotesAndSlashes() {
		assertEquals("Spawn Warp", CommandTextUtil.normalizeBondName("  \"Spawn Warp\"  "));
		assertEquals("base", CommandTextUtil.normalizeBondName("base"));
		assertNull(CommandTextUtil.normalizeBondName("   "));
		assertNull(CommandTextUtil.normalizeBondName("\"\""));

		assertEquals("tp @p 0 64 0", CommandTextUtil.normalizeCommand("/tp @p 0 64 0"));
		assertEquals("tp @p 0 64 0", CommandTextUtil.normalizeCommand("  \"///tp @p 0 64 0\"  "));
		assertEquals("say hello \"world\"", CommandTextUtil.normalizeCommand("say hello \"world\""));
		assertNull(CommandTextUtil.normalizeCommand("/"));
		assertNull(CommandTextUtil.normalizeCommand("   "));

		assertEquals("\"Spawn Warp\"", CommandTextUtil.formatSuggestion("Spawn Warp"));
		assertEquals("base", CommandTextUtil.formatSuggestion("base"));
	}

	@Test
	void commandPlateCrudAndPlateRemovalWorkCleanly() {
		StasisSavedData data = new StasisSavedData();
		PlateKey plateA = new PlateKey(Level.OVERWORLD, new BlockPos(12, 64, -30));
		PlateKey plateB = new PlateKey(Level.NETHER, new BlockPos(5, 80, 9));

		data.addCommandPlate(new CommandPlateData("Alpha", Level.OVERWORLD, plateA.pos(), "say alpha"));
		data.addCommandPlate(new CommandPlateData("beta", Level.NETHER, plateB.pos(), "say beta"));

		assertTrue(data.hasCommandPlateAt(plateA));
		assertNotNull(data.getCommandPlateByName("ALPHA"));
		assertEquals("say alpha", data.getCommandPlateAt(plateA).command());

		CommandPlateData edited = data.editCommandPlate("alpha", "say updated");
		assertNotNull(edited);
		assertEquals("Alpha", edited.name());
		assertEquals("say updated", data.getCommandPlateAt(plateA).command());

		List<CommandPlateData> listed = data.getCommandPlatesView();
		assertEquals(2, listed.size());
		assertEquals("Alpha", listed.get(0).name());
		assertEquals("beta", listed.get(1).name());

		UUID chamberId = UUID.randomUUID();
		data.putChamber(chamberId, new ChamberData(Level.OVERWORLD, plateA.pos(), UUID.randomUUID()));
		int removedChambers = data.removeAllAtPlate(plateA);
		assertEquals(1, removedChambers);
		assertFalse(data.hasCommandPlateAt(plateA));
		assertNull(data.getCommandPlateByName("Alpha"));

		CommandPlateData deletedB = data.removeCommandPlateByName("BETA");
		assertNotNull(deletedB);
		assertFalse(data.hasCommandPlateAt(plateB));
		assertTrue(data.getCommandPlatesView().isEmpty());
	}

	@Test
	void codecRoundTripsCommandPlatesAndRemainsBackwardCompatible() {
		StasisSavedData original = new StasisSavedData();
		PlateKey plateKey = new PlateKey(Level.END, new BlockPos(100, 50, -200));
		original.addCommandPlate(new CommandPlateData("EndGate", Level.END, plateKey.pos(), "say recalled"));

		DataResult<Tag> encoded = StasisSavedData.CODEC.encodeStart(NbtOps.INSTANCE, original);
		CompoundTag tag = (CompoundTag) encoded.getOrThrow();

		StasisSavedData decoded = StasisSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
		CommandPlateData decodedPlate = decoded.getCommandPlateByName("endgate");
		assertNotNull(decodedPlate);
		assertEquals("EndGate", decodedPlate.name());
		assertEquals(Level.END, decodedPlate.dimension());
		assertEquals(plateKey.pos(), decodedPlate.platePos());
		assertEquals("say recalled", decodedPlate.command());

		CompoundTag legacyTag = tag.copy();
		legacyTag.remove("command_plates");
		StasisSavedData legacyDecoded = StasisSavedData.CODEC.parse(NbtOps.INSTANCE, legacyTag).getOrThrow();
		assertTrue(legacyDecoded.getCommandPlatesView().isEmpty());
	}
}
