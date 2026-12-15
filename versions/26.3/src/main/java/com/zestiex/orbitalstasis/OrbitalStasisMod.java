package com.zestiex.orbitalstasis;

import com.zestiex.orbitalstasis.command.OrbitalStasisCommand;
import com.zestiex.orbitalstasis.core.ChamberManager;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Main mod entrypoint for OrbitalStasis (Minecraft 26.3), supporting both Singleplayer
 * integrated servers and Dedicated Servers with zero client installation required for multiplayer.
 */
public class OrbitalStasisMod implements ModInitializer {
	public static final String MOD_ID = "orbital_stasis";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ChamberManager.registerEvents();
		OrbitalStasisCommand.register();
		LOGGER.info("OrbitalStasis server-side wireless stasis mod initialized");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
