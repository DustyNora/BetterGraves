package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.dustynora.bettergraves.config.AnnotationHandler;
import com.dustynora.bettergraves.config.Config;
import com.dustynora.bettergraves.config.annotation.ConfigDataBoolean;
import com.dustynora.bettergraves.config.annotation.ConfigDataInt;
import com.dustynora.bettergraves.config.annotation.ConfigDataParsedDuration;
import com.dustynora.bettergraves.util.ParsedDuration;

class ConfigBehaviorTest {
    @Test
    void loadsCurrentRecoveryCompassSettings() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("RecoveryCompass.Enabled", true);
        yaml.set("RecoveryCompass.EnchantedGlow", true);
        yaml.set("RecoveryCompass.RespawnWindow", "5m");

        CompassSettings settings = new CompassSettings();
        new AnnotationHandler().load(yaml, settings);

        assertTrue(settings.isEnabled());
        assertTrue(settings.isEnchantedGlow());
        assertEquals(300_000L, settings.getRespawnWindow().getMillis());
    }

    @Test
    void displayEntityDamageDefaultsToDisabledAndEquipmentVisibilityIsIndependent() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("DisplayEntity.ShowArmor.Helmet", false);
        yaml.set("DisplayEntity.ShowOffHand", false);
        yaml.set("GlowingEffect.Brightness.Block", 12);
        yaml.set("GlowingEffect.Brightness.Sky", 14);

        DisplaySettings settings = new DisplaySettings();
        new AnnotationHandler().load(yaml, settings);

        assertFalse(settings.isNonLivingDamageAllowed());
        assertFalse(settings.isLivingDamageAllowed());
        assertTrue(settings.isPlayerModelEnabled());
        assertFalse(settings.isHelmetShown());
        assertTrue(settings.isChestplateShown());
        assertTrue(settings.isMainHandShown());
        assertFalse(settings.isOffHandShown());
        assertEquals(12, settings.getBlockBrightness());
        assertEquals(14, settings.getSkyBrightness());
    }

    @Test
    void loadsCompassParticleAppearanceAndPacingSettings() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("RecoveryCompass.ParticleGuide.Particle", "FLAME");
        yaml.set("RecoveryCompass.ParticleGuide.Count", 5);
        yaml.set("RecoveryCompass.ParticleGuide.StepSize", 4);
        yaml.set("RecoveryCompass.ParticleGuide.StepTicks", 2);
        yaml.set("RecoveryCompass.ParticleGuide.DurationTicks", 80);

        CompassGuideSettings settings = new CompassGuideSettings();
        new AnnotationHandler().load(yaml, settings);

        assertEquals("FLAME", settings.particle);
        assertEquals(5, settings.count);
        assertEquals(4, settings.stepSize);
        assertEquals(2, settings.stepTicks);
        assertEquals(80, settings.durationTicks);
    }

    @Test
    void addsPrivateDeathNoticeDefaultsWithoutOverwritingExplicitChoices() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("DeathNotice.Visibility", "PUBLIC");
        yaml.set("DeathNotice.ShowPlayerHead", false);
        yaml.set("RecoveryCompass.ParticleGuide.Particle", "FLAME");
        Config config = mock(Config.class);
        when(config.getData()).thenReturn(yaml);
        doCallRealMethod().when(config).loadValues();
        doNothing().when(config).saveData();

        config.loadValues();

        assertEquals("PUBLIC", yaml.getString("DeathNotice.Visibility"));
        assertFalse(yaml.getBoolean("DeathNotice.ShowPlayerHead"));
        assertTrue(yaml.getBoolean("DeathNotice.Enabled"));
        assertTrue(yaml.getBoolean("DeathNotice.ShowPlayerName"));
        assertTrue(yaml.getString("DeathNotice.Format").contains("%x%"));
        assertEquals("FLAME", yaml.getString("RecoveryCompass.ParticleGuide.Particle"));
        assertEquals(3, yaml.getInt("RecoveryCompass.ParticleGuide.Count"));
        assertEquals(3, yaml.getInt("RecoveryCompass.ParticleGuide.StepSize"));
        assertEquals(1, yaml.getInt("RecoveryCompass.ParticleGuide.StepTicks"));
        assertEquals(100, yaml.getInt("RecoveryCompass.ParticleGuide.DurationTicks"));
        verify(config).saveData();
    }

    private static final class DisplaySettings {
        @ConfigDataBoolean(path = "DisplayEntity.ShowPlayerModel")
        private boolean playerModelEnabled = true;
        @ConfigDataBoolean(path = "DisplayEntity.ShowArmor.Helmet")
        private boolean helmetShown = true;
        @ConfigDataBoolean(path = "DisplayEntity.ShowArmor.Chestplate")
        private boolean chestplateShown = true;
        @ConfigDataBoolean(path = "DisplayEntity.ShowMainHand")
        private boolean mainHandShown = true;
        @ConfigDataBoolean(path = "DisplayEntity.ShowOffHand")
        private boolean offHandShown = true;
        @ConfigDataBoolean(path = "DisplayEntity.Damage.AllowNonLivingEntities")
        private boolean nonLivingDamageAllowed;
        @ConfigDataBoolean(path = "DisplayEntity.Damage.AllowLivingEntities")
        private boolean livingDamageAllowed;
        @ConfigDataInt(path = "GlowingEffect.Brightness.Block")
        private int blockBrightness;
        @ConfigDataInt(path = "GlowingEffect.Brightness.Sky")
        private int skyBrightness;

        boolean isPlayerModelEnabled() { return playerModelEnabled; }
        boolean isHelmetShown() { return helmetShown; }
        boolean isChestplateShown() { return chestplateShown; }
        boolean isMainHandShown() { return mainHandShown; }
        boolean isOffHandShown() { return offHandShown; }
        boolean isNonLivingDamageAllowed() { return nonLivingDamageAllowed; }
        boolean isLivingDamageAllowed() { return livingDamageAllowed; }
        int getBlockBrightness() { return blockBrightness; }
        int getSkyBrightness() { return skyBrightness; }
    }

    private static final class CompassGuideSettings {
        @com.dustynora.bettergraves.config.annotation.ConfigDataString(path = "RecoveryCompass.ParticleGuide.Particle")
        private String particle = "ENCHANT";
        @ConfigDataInt(path = "RecoveryCompass.ParticleGuide.Count")
        private int count = 3;
        @ConfigDataInt(path = "RecoveryCompass.ParticleGuide.StepSize")
        private int stepSize = 3;
        @ConfigDataInt(path = "RecoveryCompass.ParticleGuide.StepTicks")
        private int stepTicks = 1;
        @ConfigDataInt(path = "RecoveryCompass.ParticleGuide.DurationTicks")
        private int durationTicks = 100;
    }
    private static final class CompassSettings {
        @ConfigDataBoolean(path = "RecoveryCompass.Enabled")
        private boolean enabled;
        @ConfigDataBoolean(path = "RecoveryCompass.EnchantedGlow")
        private boolean enchantedGlow;
        @ConfigDataParsedDuration(path = "RecoveryCompass.RespawnWindow")
        private ParsedDuration respawnWindow;

        boolean isEnabled() { return enabled; }
        boolean isEnchantedGlow() { return enchantedGlow; }
        ParsedDuration getRespawnWindow() { return respawnWindow; }
    }
}
