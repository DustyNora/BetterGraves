package com.dustynora.bettergraves.storage;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.graves.Grave;
import com.dustynora.bettergraves.config.YamlFile;

public class GraveLocations extends YamlFile {
	public GraveLocations(BetterGraves plugin) {
		super(plugin, new File(plugin.getDataFolder(), "Graves.yml"), true);
	}

	@Override
	public void loadValues() {
	}

	@Override
	public void onFileCreation() {
	}

	public void setGraves(List<Grave> graves) {
		ArrayList<GravesConfig> gravesConfig = new ArrayList<GravesConfig>();
		for (Grave grave : graves) {
			gravesConfig.add(grave.getGravesConfig());
		}
		setGrave(gravesConfig);
	}

	public void setGrave(List<GravesConfig> grave) {
		setValue("graves", grave);
	}

	public void setBrokenGrave(List<GravesConfig> grave) {
		setValue("brokengraves", grave);
	}

	public void setBrokenGraves(List<Grave> brokenGraves) {
		ArrayList<GravesConfig> gravesConfig = new ArrayList<GravesConfig>();
		for (Grave grave : brokenGraves) {
			gravesConfig.add(grave.getGravesConfig());
		}
		setBrokenGrave(gravesConfig);
	}

	@SuppressWarnings("unchecked")
	public List<GravesConfig> loadGraves() {
		if (getData() != null) {
			return (List<GravesConfig>) getData().getList("graves");
		} else {
			BetterGraves.getPlugin().debug("Graves.yml: Data == null");
			return new ArrayList<GravesConfig>();
		}
	}

	@SuppressWarnings("unchecked")
	public List<GravesConfig> loadBrokenGraves() {
		if (getData() != null) {
			return (List<GravesConfig>) getData().getList("brokengraves");
		} else {
			BetterGraves.getPlugin().debug("Graves.yml: Data == null");
			return new ArrayList<GravesConfig>();
		}
	}
}
