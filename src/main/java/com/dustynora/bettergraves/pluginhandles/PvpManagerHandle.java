package com.dustynora.bettergraves.pluginhandles;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.dustynora.bettergraves.BetterGraves;

import me.chancesd.pvpmanager.PvPManager;

public class PvpManagerHandle {
	private BetterGraves plugin;
	private PvPManager pvpmanager;

	public PvpManagerHandle(BetterGraves plugin) {
		this.plugin = plugin;
		// Check if PvPManager is enabled
		if (Bukkit.getPluginManager().isPluginEnabled("PvPManager")) {
			pvpmanager = (PvPManager) Bukkit.getPluginManager().getPlugin("PvPManager");
			this.plugin.getLogger().info("PvPManager support loaded");
		}
	}

	public boolean canHaveGrave(Player p) {
		if (pvpmanager != null) {
			return !pvpmanager.getPlayerManager().get(p).isInCombat();
		}
		return true;
	}
}
