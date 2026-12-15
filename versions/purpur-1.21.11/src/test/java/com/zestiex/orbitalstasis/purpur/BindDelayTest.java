package com.zestiex.orbitalstasis.purpur;

import com.zestiex.orbitalstasis.purpur.core.PurpurChamberManager;
import com.zestiex.orbitalstasis.purpur.data.BlockPosKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BindDelayTest {
	@Test
	void bindDelayIsTwentyFiveTicks() {
		assertEquals(25, PurpurChamberManager.BIND_DELAY_TICKS);
		assertEquals(10, PurpurChamberManager.RECALL_TICKET_DURATION_TICKS);
		assertEquals(1, PurpurChamberManager.RECALL_TICKET_RADIUS);
	}

	@Test
	void bindsAfterTwentyFiveConsecutiveTicksOnSamePlate() {
		BlockPosKey platePos = new BlockPosKey(12, 64, -8);
		BlockPosKey trackedPos = null;
		int ticks = 0;

		for (int i = 1; i < PurpurChamberManager.BIND_DELAY_TICKS; i++) {
			ticks = PurpurChamberManager.nextBindTickCount(trackedPos, ticks, platePos);
			trackedPos = platePos;
			assertEquals(i, ticks);
			assertFalse(PurpurChamberManager.isBindReady(ticks));
		}

		ticks = PurpurChamberManager.nextBindTickCount(trackedPos, ticks, platePos);
		assertEquals(PurpurChamberManager.BIND_DELAY_TICKS, ticks);
		assertTrue(PurpurChamberManager.isBindReady(ticks));
	}

	@Test
	void leavingOrChangingPlateResetsTimer() {
		BlockPosKey firstPlate = new BlockPosKey(0, 64, 0);
		BlockPosKey otherPlate = new BlockPosKey(1, 64, 0);

		assertEquals(0, PurpurChamberManager.nextBindTickCount(firstPlate, 15, null));
		assertEquals(1, PurpurChamberManager.nextBindTickCount(firstPlate, 15, otherPlate));
	}

	@Test
	void uncrouchingResetsBindTimerEvenOnSamePlate() {
		BlockPosKey platePos = new BlockPosKey(4, 64, 4);

		assertEquals(0, PurpurChamberManager.nextBindTickCount(null, 0, platePos, false));
		assertEquals(0, PurpurChamberManager.nextBindTickCount(platePos, 15, platePos, false));

		int readyTicks = PurpurChamberManager.nextBindTickCount(platePos, PurpurChamberManager.BIND_DELAY_TICKS - 1, platePos, true);
		assertEquals(PurpurChamberManager.BIND_DELAY_TICKS, readyTicks);
		assertTrue(PurpurChamberManager.isBindReady(readyTicks));
	}

	@Test
	void optionalCrouchAllowsBindingWithoutCrouchingWhenDisabled() {
		BlockPosKey platePos = new BlockPosKey(4, 64, 4);

		assertEquals(0, PurpurChamberManager.nextBindTickCount(platePos, 15, platePos, true, false));

		int ticks = 0;
		BlockPosKey trackedPos = null;
		for (int i = 1; i <= PurpurChamberManager.BIND_DELAY_TICKS; i++) {
			ticks = PurpurChamberManager.nextBindTickCount(trackedPos, ticks, platePos, false, false);
			trackedPos = platePos;
			assertEquals(i, ticks);
		}
		assertTrue(PurpurChamberManager.isBindReady(ticks));
	}
}
