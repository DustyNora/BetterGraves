package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.dustynora.bettergraves.config.YamlFile;

class YamlAtomicSaveTest {
    @TempDir Path directory;
    private static final class TestYaml extends YamlFile {
        TestYaml(JavaPlugin plugin,Path file){super(plugin,file.toFile(),false);}
        @Override public void loadValues(){}
        @Override public void onFileCreation(){}
    }
    public static final class BrokenSerializable implements ConfigurationSerializable {
        @Override public Map<String,Object> serialize(){throw new IllegalStateException("forced serializer failure");}
    }
    @Test void failedSerializationNeverReplacesTheLastGoodFile() throws Exception {
        Path file=directory.resolve("Graves.yml");Files.writeString(file,"sentinel: last-known-good\n");
        JavaPlugin plugin=mock(JavaPlugin.class);
        TestYaml yaml=new TestYaml(plugin,file);
        ConfigurationSerialization.registerClass(BrokenSerializable.class,"BetterGravesBrokenSerializableTest");
        try {
            yaml.getData().set("unsupported",new BrokenSerializable());
            assertThrows(RuntimeException.class,yaml::saveData);
            assertEquals("sentinel: last-known-good\n",Files.readString(file));
            assertFalse(Files.exists(directory.resolve("Graves.yml.tmp")));
        } finally {
            ConfigurationSerialization.unregisterClass(BrokenSerializable.class);
        }
    }
}
