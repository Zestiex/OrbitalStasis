package com.zestiex.orbitalstasis.purpur;

import com.zestiex.orbitalstasis.purpur.core.PurpurChamberManager;
import com.zestiex.orbitalstasis.purpur.util.ItemTagHelper;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemTagHelperTest {
	@Test
	void parsesValidUuidsAndRejectsMissingOrMalformed() {
		UUID id = UUID.randomUUID();
		assertEquals(id, ItemTagHelper.parseChamberId(id.toString()));
		assertNull(ItemTagHelper.parseChamberId(null));
		assertNull(ItemTagHelper.parseChamberId(""));
		assertNull(ItemTagHelper.parseChamberId("not-a-valid-uuid"));
	}

	@Test
	void recognizesFishingRodAndGoatHornAsBindableMaterials() {
		assertTrue(ItemTagHelper.isBindableMaterial(Material.FISHING_ROD));
		assertTrue(ItemTagHelper.isBindableMaterial(Material.GOAT_HORN));
		assertFalse(ItemTagHelper.isBindableMaterial(Material.STICK));
		assertFalse(ItemTagHelper.isBindableMaterial(Material.AIR));
		assertFalse(ItemTagHelper.isBindableMaterial(null));
	}

	@Test
	void allowsRebindingFishingRodAndGoatHornWhenChamberIsStale() {
		UUID activeId = UUID.randomUUID();
		UUID staleId = UUID.randomUUID();

		assertTrue(PurpurChamberManager.isBindableFishingRod(Material.FISHING_ROD, null, id -> true));
		assertFalse(PurpurChamberManager.isBindableFishingRod(Material.FISHING_ROD, activeId, id -> id.equals(activeId)));
		assertTrue(PurpurChamberManager.isBindableFishingRod(Material.FISHING_ROD, staleId, id -> id.equals(activeId)));
		assertFalse(PurpurChamberManager.isBindableFishingRod(Material.STICK, null, id -> false));

		assertTrue(PurpurChamberManager.isBindableGoatHorn(Material.GOAT_HORN, 1, null, id -> true));
		assertFalse(PurpurChamberManager.isBindableGoatHorn(Material.GOAT_HORN, 1, activeId, id -> id.equals(activeId)));
		assertTrue(PurpurChamberManager.isBindableGoatHorn(Material.GOAT_HORN, 1, staleId, id -> id.equals(activeId)));
		assertFalse(PurpurChamberManager.isBindableGoatHorn(Material.GOAT_HORN, 2, staleId, id -> false));
	}

	@Test
	void tracksAliveGoatHornsWithoutRequiringEntityWorldAdd() {
		assertTrue(PurpurChamberManager.shouldTrackHornItem(false, Material.GOAT_HORN));
		assertFalse(PurpurChamberManager.shouldTrackHornItem(true, Material.GOAT_HORN));
		assertFalse(PurpurChamberManager.shouldTrackHornItem(false, Material.FISHING_ROD));
		assertFalse(PurpurChamberManager.shouldTrackHornItem(false, null));
	}
}
