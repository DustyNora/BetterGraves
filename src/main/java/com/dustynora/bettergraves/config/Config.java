package com.dustynora.bettergraves.config;

import java.io.File;
import java.util.ArrayList;

import org.bukkit.Color;

import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.graves.GraveDisplayType;







import com.dustynora.bettergraves.util.ParsedDuration;

import lombok.Getter;
import com.dustynora.bettergraves.config.annotation.*;

/**
 * Plugin configuration.
 */
public class Config extends YamlFile {

	/**
	 * Creates the config instance.
	 *
	 * @param plugin Plugin instance
	 */
	public Config(BetterGraves plugin) {
		super(plugin, new File(plugin.getDataFolder(), "Config.yml"), true);
	}

	@Override
	public void loadValues() {
		ensureNewConfigDefaults();
		new AnnotationHandler().load(getData(), this);
	}

	private void ensureNewConfigDefaults() {
		java.util.Map<String, Object> defaults = java.util.Map.of(
				"DeathNotice.Enabled", true,
				"DeathNotice.Visibility", "PRIVATE",
				"DeathNotice.ShowPlayerName", true,
				"DeathNotice.ShowPlayerHead", true,
				"DeathNotice.Format", "<green>%player% 的墓地位置：<white>%x%, %y%, %z% <gray>(%world%)",
				"RecoveryCompass.ParticleGuide.Particle", "ENCHANT",
				"RecoveryCompass.ParticleGuide.Count", 3,
				"RecoveryCompass.ParticleGuide.StepSize", 3,
				"RecoveryCompass.ParticleGuide.StepTicks", 1,
				"RecoveryCompass.ParticleGuide.DurationTicks", 100);
		boolean changed = false;
		for (var entry : defaults.entrySet()) {
			if (!getData().isSet(entry.getKey())) {
				getData().set(entry.getKey(), entry.getValue());
				changed = true;
			}
		}
		if (changed) {
			saveData();
		}
	}

	@Override
	public void onFileCreation() {
		// YamlFile copies the bundled default resource before invoking this hook.
	}


	@Getter
	@ConfigDataBoolean(path = "Breaking.Own.RequireBreakTime", fallbackPath = "Breaking.Default.RequireBreakTime")
	private boolean breakOwnGraveRequireBreakTime = false;

	@Getter
	@ConfigDataParsedDuration(path = "Breaking.Own.BreakTime", fallbackPath = "Breaking.Default.BreakTime")
	private ParsedDuration breakOwnGraveTime = ParsedDuration.ofMillis(20000);

	@Getter
	@ConfigDataParsedDuration(path = "Breaking.Own.HitTimeout", fallbackPath = "Breaking.Default.HitTimeout")
	private ParsedDuration breakOwnGraveHitTimeout = ParsedDuration.ofMillis(5000);

	@Getter
	@ConfigDataBoolean(path = "Breaking.Own.SendMessage", fallbackPath = "Breaking.Default.SendMessage")
	private boolean breakOwnGraveSendMessage = true;

	@Getter
	@ConfigDataBoolean(path = "Breaking.Own.ActionBarMessage", fallbackPath = "Breaking.Default.ActionBarMessage")
	private boolean breakOwnGraveActionBarMessage = true;

	/**
	 * Enables breaking other players' graves.
	 */
	@Getter
	@ConfigDataBoolean(path = "Breaking.Other.Enabled")
	private boolean breakOtherGravesEnabled = false;

	@Getter
	@ConfigDataBoolean(path = "Breaking.Other.RequirePermission")
	private boolean breakOtherGravesRequirePermission = true;

	@Getter
	@ConfigDataParsedDuration(path = "Breaking.Other.TimeOutBeforeBreakable")
	private ParsedDuration breakOtherGravesTimeBeforeBreakable = ParsedDuration.ofMillis(0);

	@Getter
	@ConfigDataBoolean(path = "Breaking.Other.RequireBreakTime", fallbackPath = "Breaking.Default.RequireBreakTime")
	private boolean breakOtherGravesRequireBreakTime = false;

	@Getter
	@ConfigDataParsedDuration(path = "Breaking.Other.BreakTime", fallbackPath = "Breaking.Default.BreakTime")
	private ParsedDuration breakOtherGravesTime = ParsedDuration.ofMillis(20000);

	@Getter
	@ConfigDataParsedDuration(path = "Breaking.Other.HitTimeout", fallbackPath = "Breaking.Default.HitTimeout")
	private ParsedDuration breakOtherGravesHitTimeout = ParsedDuration.ofMillis(5000);

	@Getter
	@ConfigDataBoolean(path = "Breaking.Other.SendMessage", fallbackPath = "Breaking.Default.SendMessage")
	private boolean breakOtherGravesSendMessage = true;

	@Getter
	@ConfigDataBoolean(path = "Breaking.Other.ActionBarMessage", fallbackPath = "Breaking.Default.ActionBarMessage")
	private boolean breakOtherGravesActionBarMessage = true;

	@Getter
	@ConfigDataBoolean(path = "RecoveryCompass.Enabled")
	private boolean recoveryCompassEnabled = true;

	@Getter
	@ConfigDataBoolean(path = "RecoveryCompass.UseRecoveryCompass")
	private boolean useRecoveryCompass = true;

	@Getter
	@ConfigDataBoolean(path = "RecoveryCompass.EnchantedGlow")
	private boolean recoveryCompassEnchantedGlow = true;

	@Getter
	@ConfigDataParsedDuration(path = "RecoveryCompass.RespawnWindow")
	private ParsedDuration recoveryCompassRespawnWindow = ParsedDuration.parse("5m");

	@Getter
	@ConfigDataString(path = "RecoveryCompass.Name")
	private String recoveryCompassName = "&b墓地回溯指南针";

	@Getter
	@ConfigDataString(path = "RecoveryCompass.Lore")
	private String recoveryCompassLore = "&7右键显示墓地坐标并生成粒子指引";

	@Getter
	@ConfigDataBoolean(path = "RecoveryCompass.ParticleGuide.Enabled")
	private boolean recoveryCompassParticleGuideEnabled = true;

	@Getter
	@ConfigDataInt(path = "RecoveryCompass.ParticleGuide.MaxDistance")
	private int recoveryCompassParticleGuideMaxDistance = 256;

	@Getter
	@ConfigDataString(path = "RecoveryCompass.ParticleGuide.Particle")
	private String recoveryCompassParticleGuideParticleName = "ENCHANT";

	@ConfigDataInt(path = "RecoveryCompass.ParticleGuide.Count")
	private int recoveryCompassParticleGuideCount = 3;

	@ConfigDataInt(path = "RecoveryCompass.ParticleGuide.StepSize")
	private int recoveryCompassParticleGuideStepSize = 3;

	@ConfigDataInt(path = "RecoveryCompass.ParticleGuide.StepTicks")
	private int recoveryCompassParticleGuideStepTicks = 1;

	@ConfigDataInt(path = "RecoveryCompass.ParticleGuide.DurationTicks")
	private int recoveryCompassParticleGuideDurationTicks = 100;

	public org.bukkit.Particle getRecoveryCompassParticleGuideParticle() {
		try {
			org.bukkit.Particle particle = org.bukkit.Particle.valueOf(
					recoveryCompassParticleGuideParticleName.trim().toUpperCase(java.util.Locale.ROOT));
			return particle.getDataType() == Void.class ? particle : org.bukkit.Particle.ENCHANT;
		} catch (RuntimeException error) {
			return org.bukkit.Particle.ENCHANT;
		}
	}

	public int getRecoveryCompassParticleGuideCount() {
		return Math.max(1, Math.min(50, recoveryCompassParticleGuideCount));
	}

	public int getRecoveryCompassParticleGuideStepSize() {
		return Math.max(1, Math.min(16, recoveryCompassParticleGuideStepSize));
	}

	public int getRecoveryCompassParticleGuideStepTicks() {
		return Math.max(1, Math.min(20, recoveryCompassParticleGuideStepTicks));
	}

	public int getRecoveryCompassParticleGuideDurationTicks() {
		return Math.max(1, Math.min(1200, recoveryCompassParticleGuideDurationTicks));
	}

	@Getter
	@ConfigDataParsedDuration(path = "RecoveryCompass.ParticleGuide.Cooldown")
	private ParsedDuration recoveryCompassParticleGuideCooldown = ParsedDuration.ofMillis(2000);

	@Getter
	@ConfigDataListString(path = "DisabledWorlds")
	private ArrayList<String> disabledWorlds = new ArrayList<String>();

	@Getter
	@ConfigDataBoolean(path = "KeepAllExp")
	private boolean keepAllExp = false;

	@Getter
	@ConfigDataBoolean(path = "DropItemsOnGraveRemoval")
	private boolean dropItemsOnGraveRemoval = true;

	@Getter
	@ConfigDataBoolean(path = "GlowingEffect.Enabled")
	private boolean glowingEffectNearGrave = true;

	@Getter
	@ConfigDataInt(path = "GlowingEffect.Distance")
	private int glowingEffectDistance = 64;

	@Getter
	@ConfigDataString(path = "GraveTimeLimit")
	private String graveTimeLimit = "";

	@Getter
	@ConfigDataString(path = "BrokenGraveTimeLimit")
	private String brokenGraveTimeLimit = "7d";

	@Getter
	@ConfigDataInt(path = "GraveClaimDistance")
	private int graveClaimDistance = 10;

	@Getter
	@ConfigDataInt(path = "PercentageDrops")
	private int percentageDrops = 100;

	@Getter
	@ConfigDataInt(path = "GraveLimit")
	private int graveLimit = 10;

	@Getter
	@ConfigDataString(path = "KeepItemsWithLore")
	private String keepItemsWithLore = "";

	/** Display marker used for newly created graves. */
	@Getter
	@ConfigDataString(path = "GraveDisplayType")
	private String graveDisplayType = GraveDisplayType.PLAYER_HEAD.name();

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowPlayerModel")
	private boolean displayEntityShowPlayerModel = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowArmor.Enabled")
	private boolean displayEntityShowArmor = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowArmor.Helmet")
	private boolean displayEntityShowHelmet = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowArmor.Chestplate")
	private boolean displayEntityShowChestplate = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowArmor.Leggings")
	private boolean displayEntityShowLeggings = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowArmor.Boots")
	private boolean displayEntityShowBoots = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowMainHand")
	private boolean displayEntityShowMainHand = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.ShowOffHand")
	private boolean displayEntityShowOffHand = true;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.Damage.AllowNonLivingEntities")
	private boolean displayEntityAllowNonLivingDamage = false;

	@Getter
	@ConfigDataBoolean(path = "DisplayEntity.Damage.AllowLivingEntities")
	private boolean displayEntityAllowLivingDamage = false;

	@Getter
	@ConfigDataBoolean(path = "GlowingEffect.Text")
	private boolean glowingEffectText = true;

	@Getter
	@ConfigDataBoolean(path = "GlowingEffect.Head")
	private boolean glowingEffectHead = true;

		@ConfigDataInt(path = "GlowingEffect.ViewRange")
	private int glowingEffectViewRange = 96;

		@ConfigDataInt(path = "GlowingEffect.Brightness.Block")
	private int glowingEffectBlockBrightness = 15;

		@ConfigDataInt(path = "GlowingEffect.Brightness.Sky")
	private int glowingEffectSkyBrightness = 15;

	@ConfigDataString(path = "GlowingEffect.Color")
	private String glowingEffectColorName = "AQUA";

	public Color getGlowingEffectColor() {
		String raw = glowingEffectColorName == null ? "AQUA" : glowingEffectColorName.trim();
		if (raw.startsWith("#") && raw.length() == 7) {
			try {
				return Color.fromRGB(Integer.parseInt(raw.substring(1), 16));
			} catch (NumberFormatException ignored) {
				// Fall through to the named-color lookup.
			}
		}
		try {
			return (Color) Color.class.getField(raw.toUpperCase(java.util.Locale.ROOT)).get(null);
		} catch (ReflectiveOperationException ignored) {
			return Color.AQUA;
		}
	}

	public int getGlowingEffectBlockBrightness() {
		return Math.max(0, Math.min(15, glowingEffectBlockBrightness));
	}

	public int getGlowingEffectSkyBrightness() {
		return Math.max(0, Math.min(15, glowingEffectSkyBrightness));
	}

	public float getGlowingEffectViewRange() {
		return Math.max(1, Math.min(256, glowingEffectViewRange));
	}

	/**
	 * Gets the grave display type as an enum. Defaults to PLAYER_HEAD if config is
	 * invalid.
	 *
	 * @return Grave display type
	 */
	public GraveDisplayType getGraveDisplayTypeEnum() {
		try {
			return GraveDisplayType.valueOf(graveDisplayType.toUpperCase());
		} catch (Exception e) {
			return GraveDisplayType.PLAYER_HEAD;
		}
	}

	@Getter
	@ConfigDataBoolean(path = "CreateGraveForEmptyInventories")
	private boolean createGraveForEmptyInventories = false;

	@Getter
	@ConfigDataBoolean(path = "GiveBreakOtherGravesPermission")
	private boolean giveBreakOtherGravesPermission = false;

	@Getter
	@ConfigDataBoolean(path = "CreateBackups")
	private boolean createBackups = false;

	@Getter
	@ConfigDataString(path = "DebugLevel")
	private String debugLevel = "NONE";

	@Getter
	@ConfigDataBoolean(path = "DeathNotice.Enabled")
	private boolean deathNoticeEnabled = true;

	@Getter
	@ConfigDataString(path = "DeathNotice.Visibility")
	private String deathNoticeVisibility = "PRIVATE";

	@Getter
	@ConfigDataBoolean(path = "DeathNotice.ShowPlayerName")
	private boolean deathNoticeShowPlayerName = true;

	@Getter
	@ConfigDataBoolean(path = "DeathNotice.ShowPlayerHead")
	private boolean deathNoticeShowPlayerHead = true;

	@Getter
	@ConfigDataString(path = "DeathNotice.Format")
	private String deathNoticeFormat = "<green>%player% 的墓地位置：<white>%x%, %y%, %z% <gray>(%world%)";

	@Getter
	@ConfigDataString(path = "Format.GraveBroke")
	private String formatGraveBroke = "&aYou broke your grave!";

	@Getter
	@ConfigDataString(path = "Format.GraveBrokeOther")
	private String formatGraveBrokeOther = "&aYou broke %player%'s grave!";

	@Getter
	@ConfigDataString(path = "Format.StartedBreakingGrave")
	private String formatStartedBreakingGrave = "&aStarted breaking grave! Keep hitting to break it!";

	@Getter
	@ConfigDataString(path = "Format.StoppedBreakingGrave")
	private String formatStoppedBreakingGrave = "&aStopped breaking grave!";

	@Getter
	@ConfigDataString(path = "Format.ItemsNotInCorrectSlot")
	private String formatItemsNotInGrave = "&aSome items didn't return to the correct slot";

	@Getter
	@ConfigDataString(path = "Format.GraveLimitBreak")
	private String formatGraveLimitBreak = "&cBreaking oldest grave due to limit reached";

	@Getter
	@ConfigDataString(path = "Format.NotYourGrave")
	private String formatNotYourGrave = "&cNot your grave!";

	@Getter
	@ConfigDataString(path = "Format.ClickMessage")
	private String formatClickMessage = "&a%player%'s grave. Died at %time%. Reason: %reason%";

	@Getter
	@ConfigDataString(path = "Format.UnableToClaimDelay")
	private String formatUnableToClaimDelay = "&cNot able to claim yet! %time% left before you can claim this grave!";

	@Getter
	@ConfigDataString(path = "Format.NotEnoughPermission")
	private String formatNotEnoughPermission = "&cYou don't have permission to do that!";

	@Getter
	@ConfigDataBoolean(path = "Format.Help.RequirePermission")
	private boolean formatHelpRequirePermission = true;

	@Getter
	@ConfigDataString(path = "Format.Grave.Top")
	private String formatGraveTop = "%player% died here!";

	@Getter
	@ConfigDataString(path = "Format.Grave.Middle")
	private String formatGraveMiddle = "Died at %time%";

	@Getter
	@ConfigDataString(path = "Format.Grave.Bottom")
	private String formatGraveBottom = "Reason: %reason%";
}