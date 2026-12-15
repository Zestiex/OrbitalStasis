package com.zestiex.orbitalstasis.purpur;

import com.zestiex.orbitalstasis.purpur.command.OrbitalStasisCommand;
import com.zestiex.orbitalstasis.purpur.core.PurpurChamberManager;
import com.zestiex.orbitalstasis.purpur.data.ChamberRegistry;
import com.zestiex.orbitalstasis.purpur.listener.StasisEventListener;
import com.zestiex.orbitalstasis.purpur.util.ItemTagHelper;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.file.Path;
import java.util.logging.Level;

/**
 * Main Purpur/Paper plugin entrypoint for OrbitalStasis (Minecraft 1.21.11).
 */
public final class OrbitalStasisPlugin extends JavaPlugin {
	private PurpurChamberManager manager;
	private BukkitTask tickTask;

	@Override
	public void onEnable() {
		Path storagePath = getDataFolder().toPath().resolve("chambers.yml");
		ChamberRegistry registry;
		try {
			registry = ChamberRegistry.loadFromFile(storagePath);
		} catch (IOException ex) {
			getLogger().log(Level.WARNING, "Failed to load chambers.yml; starting with empty registry", ex);
			registry = new ChamberRegistry();
		}

		ItemTagHelper itemTagHelper = new ItemTagHelper(new NamespacedKey(this, ItemTagHelper.CHAMBER_ID_KEY));
		this.manager = new PurpurChamberManager(this, registry, itemTagHelper, storagePath);

		Bukkit.getPluginManager().registerEvents(
				new StasisEventListener(this, this.manager, itemTagHelper),
				this
		);
		PluginCommand command = getCommand("orbitalstasis");
		if (command != null) {
			OrbitalStasisCommand executor = new OrbitalStasisCommand(this.manager);
			command.setExecutor(executor);
			command.setTabCompleter(executor);
		}
		this.tickTask = Bukkit.getScheduler().runTaskTimer(this, this.manager::tick, 1L, 1L);

		for (World world : Bukkit.getWorlds()) {
			for (Chunk chunk : world.getLoadedChunks()) {
				this.manager.onChunkLoad(chunk);
			}
		}

		getLogger().info("OrbitalStasis Purpur server-side wireless stasis plugin enabled");
	}

	@Override
	public void onDisable() {
		if (this.tickTask != null) {
			this.tickTask.cancel();
			this.tickTask = null;
		}
		if (this.manager != null) {
			this.manager.shutdown();
			this.manager = null;
		}
	}
}
