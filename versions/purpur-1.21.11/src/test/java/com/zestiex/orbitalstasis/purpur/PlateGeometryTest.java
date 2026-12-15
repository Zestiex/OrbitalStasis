package com.zestiex.orbitalstasis.purpur;

import com.zestiex.orbitalstasis.purpur.util.PlateGeometry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlateGeometryTest {
	@Test
	void detectsIntersectionWithinVanillaTouchAabb() {
		assertTrue(PlateGeometry.intersectsPlateTouchBox(10, 64, -5, 10.375, 64.0, -4.625, 10.625, 64.25, -4.375));
		assertTrue(PlateGeometry.intersectsPlateTouchBox(10, 64, -5, 10.07, 64.24, -4.93, 10.15, 64.3, -4.85));
	}

	@Test
	void rejectsBoxesOutsideTouchAabb() {
		assertFalse(PlateGeometry.intersectsPlateTouchBox(10, 64, -5, 10.375, 64.25, -4.625, 10.625, 64.5, -4.375));
		assertFalse(PlateGeometry.intersectsPlateTouchBox(10, 64, -5, 10.0, 64.0, -5.0, 10.0625, 64.25, -4.5));
		assertFalse(PlateGeometry.intersectsPlateTouchBox(10, 64, -5, 10.9375, 64.0, -4.5, 11.0, 64.25, -4.25));
	}
}
