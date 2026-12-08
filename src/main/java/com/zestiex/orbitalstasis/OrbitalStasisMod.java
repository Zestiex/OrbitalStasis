package com.zestiex.orbitalstasis;

import com.zestiex.orbitalstasis.core.ChamberManager;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dedicated server entrypoint for OrbitalStasis (Minecraft 26.3).
 */
public class OrbitalStasisMod implements DedicatedServerModInitializer {
	public static final String MOD_ID = "orbital_stasis";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeServer() {
		ChamberManager.registerEvents();
		LOGGER.info("OrbitalStasis server-side wireless stasis mod initialized");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
