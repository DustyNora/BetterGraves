package com.dustynora.bettergraves.config;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Strict YAML lifecycle with atomic writes to protect the last good data file. */
public abstract class YamlFile {
    private final JavaPlugin plugin;
    private final File file;
    private FileConfiguration data;

    protected YamlFile(JavaPlugin plugin, File file, boolean createDefaultResource) {
        this.plugin = plugin;
        this.file = file;
        ensureFile(createDefaultResource);
        reloadData();
    }

    private void ensureFile(boolean createDefaultResource) {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Could not create directory " + parent);
            }
            if (!file.exists()) {
                if (createDefaultResource && plugin.getResource(file.getName()) != null) {
                    plugin.saveResource(file.getName(), false);
                } else if (!file.createNewFile()) {
                    throw new IOException("Could not create " + file);
                }
                onFileCreation();
            }
        } catch (IOException error) {
            throw new IllegalStateException("Could not initialize " + file, error);
        }
    }

    public final void reloadData() {
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file);
        } catch (IOException | InvalidConfigurationException error) {
            throw new IllegalStateException("Refusing to load or overwrite invalid YAML: " + file, error);
        }
        data = loaded;
        loadValues();
    }

    public final void saveData() {
        Path destination = file.toPath();
        Path temporary = destination.resolveSibling(file.getName() + ".tmp");
        try {
            data.save(temporary.toFile());
            try {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException error) {
            try { Files.deleteIfExists(temporary); } catch (IOException cleanupError) { error.addSuppressed(cleanupError); }
            plugin.getLogger().log(Level.SEVERE, "Could not atomically save " + file + "; original file was retained.", error);
            throw new IllegalStateException("Atomic YAML save failed; grave state was not acknowledged as persisted.", error);
        }
    }

    public void setValue(String path, Object value) { data.set(path, value); }
    public FileConfiguration getData() { return data; }
    public JavaPlugin getPlugin() { return plugin; }
    public File getFile() { return file; }
    public abstract void loadValues();
    public abstract void onFileCreation();
}
