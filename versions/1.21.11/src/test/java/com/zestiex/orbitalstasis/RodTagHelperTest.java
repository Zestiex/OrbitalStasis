package com.zestiex.orbitalstasis;

import com.zestiex.orbitalstasis.core.ChamberManager;
import com.zestiex.orbitalstasis.util.RodTagHelper;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RodTagHelperTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void writesReadsAndRemovesChamberUuidWhilePreservingOtherTags() {
		CompoundTag tag = new CompoundTag();
		tag.putString("other_mod_key", "keep_me");
		UUID chamberId = UUID.randomUUID();

		RodTagHelper.writeChamberIdToTag(tag, chamberId);
		assertEquals(chamberId, RodTagHelper.readChamberIdFromTag(tag));

		RodTagHelper.removeChamberIdFromTag(tag);
		assertNull(RodTagHelper.readChamberIdFromTag(tag));
		assertFalse(tag.isEmpty());
		assertEquals("keep_me", tag.getStringOr("other_mod_key", ""));
	}

	@Test
	void returnsNullForMissingOrMalformedChamberIds() {
		assertNull(RodTagHelper.readChamberIdFromTag(null));

		CompoundTag empty = new CompoundTag();
		assertNull(RodTagHelper.readChamberIdFromTag(empty));

		CompoundTag malformed = new CompoundTag();
		malformed.putString(RodTagHelper.CHAMBER_ID_KEY, "not-a-valid-uuid");
		assertNull(RodTagHelper.readChamberIdFromTag(malformed));

		RodTagHelper.removeChamberIdFromTag(malformed);
		assertTrue(malformed.isEmpty());
	}

	@Test
	void customDataComponentRoundTripPreservesUnrelatedEntries() {
		UUID chamberId = UUID.randomUUID();
		CompoundTag initial = new CompoundTag();
		initial.putInt("custom_flag", 7);

		CustomData withChamber = CustomData.of(initial).update(tag -> RodTagHelper.writeChamberIdToTag(tag, chamberId));
		assertEquals(chamberId, RodTagHelper.readChamberIdFromTag(withChamber.copyTag()));
		assertEquals(7, withChamber.copyTag().getIntOr("custom_flag", 0));

		CustomData cleared = withChamber.update(RodTagHelper::removeChamberIdFromTag);
		assertNull(RodTagHelper.readChamberIdFromTag(cleared.copyTag()));
		assertFalse(cleared.isEmpty());
		assertEquals(7, cleared.copyTag().getIntOr("custom_flag", 0));

		CustomData emptyWhenAlone = CustomData.EMPTY
				.update(tag -> RodTagHelper.writeChamberIdToTag(tag, chamberId))
				.update(RodTagHelper::removeChamberIdFromTag);
		assertTrue(emptyWhenAlone.isEmpty());
	}

	@Test
	void recognizesFishingRodAndGoatHornAsBindableItems() {
		assertTrue(RodTagHelper.isBindableItem(Items.FISHING_ROD));
		assertTrue(RodTagHelper.isBindableItem(Items.GOAT_HORN));
		assertFalse(RodTagHelper.isBindableItem(Items.STICK));
		assertFalse(RodTagHelper.isBindableItem(Items.AIR));
		assertFalse(RodTagHelper.isBindableItem((Item) null));
	}

	@Test
	void checksUnboundGoatHornEligibility() {
		assertTrue(ChamberManager.isUnboundGoatHorn(Items.GOAT_HORN, 1, false));
		assertFalse(ChamberManager.isUnboundGoatHorn(Items.GOAT_HORN, 1, true));
		assertFalse(ChamberManager.isUnboundGoatHorn(Items.GOAT_HORN, 2, false));
		assertFalse(ChamberManager.isUnboundGoatHorn(Items.GOAT_HORN, 0, false));
		assertFalse(ChamberManager.isUnboundGoatHorn(Items.FISHING_ROD, 1, false));
	}

	@Test
	void allowsRebindingFishingRodAndGoatHornWhenChamberIsStale() {
		UUID activeId = UUID.randomUUID();
		UUID staleId = UUID.randomUUID();

		assertTrue(ChamberManager.isBindableFishingRod(Items.FISHING_ROD, null, id -> true));
		assertFalse(ChamberManager.isBindableFishingRod(Items.FISHING_ROD, activeId, id -> id.equals(activeId)));
		assertTrue(ChamberManager.isBindableFishingRod(Items.FISHING_ROD, staleId, id -> id.equals(activeId)));
		assertFalse(ChamberManager.isBindableFishingRod(Items.STICK, null, id -> false));

		assertTrue(ChamberManager.isBindableGoatHorn(Items.GOAT_HORN, 1, null, id -> true));
		assertFalse(ChamberManager.isBindableGoatHorn(Items.GOAT_HORN, 1, activeId, id -> id.equals(activeId)));
		assertTrue(ChamberManager.isBindableGoatHorn(Items.GOAT_HORN, 1, staleId, id -> id.equals(activeId)));
		assertFalse(ChamberManager.isBindableGoatHorn(Items.GOAT_HORN, 2, staleId, id -> false));
	}
}
