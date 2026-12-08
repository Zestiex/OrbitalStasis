package com.zestiex.orbitalstasis;

import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.TicketType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChamberTicketConfigTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void recallTicketTargetsEntityTickingLevel31ForTenTicks() {
		int targetLevel = ChunkLevel.byStatus(FullChunkStatus.FULL) - ChamberManager.RECALL_TICKET_RADIUS;
		assertEquals(31, targetLevel);
		assertTrue(ChunkLevel.isEntityTicking(targetLevel));
		assertEquals(10, ChamberManager.RECALL_TICKET_DURATION_TICKS);
	}

	@Test
	void stasisTicketTypeSimulatesLoadsKeepsDimensionActiveAndDoesNotPersist() {
		TicketType ticketType = ChamberManager.STASIS_TICKET_TYPE;
		assertTrue(ticketType.doesLoad());
		assertTrue(ticketType.doesSimulate());
		assertTrue(ticketType.shouldKeepDimensionActive());
		assertFalse(ticketType.persist());
		assertFalse(ticketType.hasTimeout());
		assertFalse(ticketType.canExpireIfUnloaded());
	}
}
