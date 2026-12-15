package com.zestiex.orbitalstasis;

import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BindDelayTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void bindDelayIsWithinOneToOnePointFiveSeconds() {
		assertEquals(25, ChamberManager.BIND_DELAY_TICKS);
		assertTrue(ChamberManager.BIND_DELAY_TICKS >= 20 && ChamberManager.BIND_DELAY_TICKS <= 30);
	}

	@Test
	void bindsAfterTwentyFiveConsecutiveTicksOnSamePlate() {
		BlockPos platePos = new BlockPos(12, 64, -8);
		BlockPos trackedPos = null;
		int ticks = 0;

		for (int i = 1; i < ChamberManager.BIND_DELAY_TICKS; i++) {
			ticks = ChamberManager.nextBindTickCount(trackedPos, ticks, platePos);
			trackedPos = platePos;
			assertEquals(i, ticks);
			assertFalse(ChamberManager.isBindReady(ticks));
		}

		ticks = ChamberManager.nextBindTickCount(trackedPos, ticks, platePos);
		assertEquals(ChamberManager.BIND_DELAY_TICKS, ticks);
		assertTrue(ChamberManager.isBindReady(ticks));
	}

	@Test
	void leavingOrChangingPlateResetsTimer() {
		BlockPos firstPlate = new BlockPos(0, 64, 0);
		BlockPos otherPlate = new BlockPos(1, 64, 0);

		assertEquals(0, ChamberManager.nextBindTickCount(firstPlate, 15, null));
		assertEquals(1, ChamberManager.nextBindTickCount(firstPlate, 15, otherPlate));
	}

	@Test
	void uncrouchingResetsBindTimerEvenOnSamePlate() {
		BlockPos platePos = new BlockPos(4, 64, 4);

		assertEquals(0, ChamberManager.nextBindTickCount(null, 0, platePos, false));
		assertEquals(0, ChamberManager.nextBindTickCount(platePos, 15, platePos, false));

		int readyTicks = ChamberManager.nextBindTickCount(platePos, ChamberManager.BIND_DELAY_TICKS - 1, platePos, true);
		assertEquals(ChamberManager.BIND_DELAY_TICKS, readyTicks);
		assertTrue(ChamberManager.isBindReady(readyTicks));
	}

	@Test
	void optionalCrouchAllowsBindingWithoutCrouchingWhenDisabled() {
		BlockPos platePos = new BlockPos(4, 64, 4);

		assertEquals(0, ChamberManager.nextBindTickCount(platePos, 15, platePos, true, false));

		int ticks = 0;
		BlockPos trackedPos = null;
		for (int i = 1; i <= ChamberManager.BIND_DELAY_TICKS; i++) {
			ticks = ChamberManager.nextBindTickCount(trackedPos, ticks, platePos, false, false);
			trackedPos = platePos;
			assertEquals(i, ticks);
		}
		assertTrue(ChamberManager.isBindReady(ticks));
	}
}
