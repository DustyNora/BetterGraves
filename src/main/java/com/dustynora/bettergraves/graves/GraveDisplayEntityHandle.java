package com.dustynora.bettergraves.graves;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MainHand;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.dustynora.bettergraves.BetterGraves;

/** Creates the player-model (or older-version head fallback) and glowing grave head. */
public final class GraveDisplayEntityHandle {
    public static final int MODEL_ENTITY_MARKER = 1;
    public static final int GLOW_HEAD_MARKER = 2;
    private static final String MANNEQUIN_ENTITY_TYPE = "MANNEQUIN";
    private final BetterGraves plugin;
    private final NamespacedKey graveIdentityKey;

    public GraveDisplayEntityHandle(BetterGraves plugin) {
        this.plugin = plugin;
        this.graveIdentityKey = new NamespacedKey(plugin, "grave_display_id");
    }

    /**
     * Creates a Paper Mannequin when the running server provides that API. On earlier
     * 1.21.x servers, it creates a player-head display instead so the grave remains
     * visible without linking against classes that do not exist on those versions.
     */
    public Entity createModelEntity(Grave grave) {
        var record = grave.getGravesConfig();
        Location location = record.getLocation().getBlock().getLocation().add(0.5, 0.02, 0.5);

        Entity model = createMannequinIfSupported(location, grave);
        if (model == null) {
            model = createPlayerHeadDisplay(location.clone().add(0, 0.53, 0), grave, 0.8f, false);
        }

        markEntity(model, grave, MODEL_ENTITY_MARKER);
        return model;
    }

    /** Paper-only Mannequin and profile APIs are loaded reflectively. */
    private Entity createMannequinIfSupported(Location location, Grave grave) {
        Entity mannequin = null;
        try {
            EntityType mannequinType = EntityType.valueOf(MANNEQUIN_ENTITY_TYPE);
            Object profile = createPaperProfile(grave);
            boolean profileComplete = completePaperProfileFromCache(profile);
            mannequin = location.getWorld().spawnEntity(location, mannequinType);
            if (!(mannequin instanceof LivingEntity living)) {
                mannequin.remove();
                return null;
            }

            living.setAI(false);
            living.setGravity(false);
            living.setSilent(true);
            living.setPersistent(true);
            living.setInvulnerable(false);
            living.setCanPickupItems(false);
            living.setRemoveWhenFarAway(false);
            applyEquipment(living.getEquipment(), grave);
            setNoEquipmentDrops(living.getEquipment());

            Class<?> mannequinApi = Class.forName("org.bukkit.entity.Mannequin");
            invoke(mannequinApi, mannequin, "setImmovable", new Class<?>[] { boolean.class }, true);
            invoke(mannequinApi, mannequin, "setMainHand", new Class<?>[] { MainHand.class }, MainHand.RIGHT);
            setAllSkinParts(mannequin);
            setMannequinProfile(mannequin, profile);
            if (!profileComplete) {
                scheduleProfileUpdate(mannequin, profile, location, grave.getGravesConfig().getPlayerName());
            }
            return mannequin;
        } catch (IllegalArgumentException | ReflectiveOperationException | LinkageError unavailable) {
            if (mannequin != null && !mannequin.isDead()) mannequin.remove();
            plugin.debug("Paper Mannequin API is unavailable; using the player-head grave display.");
            return null;
        }
    }

    private Object createPaperProfile(Grave grave) throws ReflectiveOperationException {
        Class<?> paperProfileType = Class.forName("com.destroystokyo.paper.profile.PlayerProfile");
        Object profile = Bukkit.class.getMethod("createProfile", UUID.class, String.class)
                .invoke(null, grave.getGravesConfig().getUuid(), grave.getGravesConfig().getPlayerName());
        if (!paperProfileType.isInstance(profile)) {
            throw new IllegalStateException("Server profile factory returned an unsupported profile type");
        }
        return profile;
    }

    private boolean completePaperProfileFromCache(Object profile) throws ReflectiveOperationException {
        Class<?> paperProfile = Class.forName("com.destroystokyo.paper.profile.PlayerProfile");
        Object result = invoke(paperProfile, profile, "completeFromCache",
                new Class<?>[] { boolean.class, boolean.class }, true, true);
        return Boolean.TRUE.equals(result);
    }

    private void scheduleProfileUpdate(Entity mannequin, Object profile, Location location, String playerName)
            throws ReflectiveOperationException {
        Class<?> paperProfile = Class.forName("com.destroystokyo.paper.profile.PlayerProfile");
        Object updateResult = invoke(paperProfile, profile, "update", new Class<?>[0]);
        if (updateResult instanceof java.util.concurrent.CompletionStage<?> update) {
            update.thenAccept(updated -> plugin.getBukkitScheduler().runTask(plugin,
                    () -> setMannequinProfileSafely(mannequin, updated, playerName), location));
        }
    }
    public Entity findModelEntity(Grave grave) {
        UUID storedUuid = grave.getGravesConfig().getDisplayUUID();
        if (storedUuid != null) {
            Entity stored = Bukkit.getEntity(storedUuid);
            if (stored != null && !stored.isDead() && isMarked(stored, MODEL_ENTITY_MARKER)) {
                return stored;
            }
        }

        Location location = grave.getGravesConfig().getLocation();
        for (Entity entity : location.getWorld().getNearbyEntities(location, 2.5, 3.0, 2.5)) {
            if (isModelDisplay(entity) && isMarked(entity, MODEL_ENTITY_MARKER)
                    && belongsToGrave(entity, grave)) {
                return entity;
            }
        }
        return null;
    }

    public void removeModelEntity(Grave grave) {
        Entity model = findModelEntity(grave);
        if (model != null && !model.isDead()) model.remove();
        grave.getGravesConfig().setDisplayUUID(null);
    }

    public void faceModelTo(Grave grave, Location viewerLocation) {
        Entity model = findModelEntity(grave);
        if (model == null) {
            model = findGlowingHeadDisplay(grave);
        }
        if (model == null || model.isDead() || viewerLocation == null || viewerLocation.getWorld() == null
                || !viewerLocation.getWorld().getUID().equals(model.getWorld().getUID())) {
            return;
        }

        double dx = viewerLocation.getX() - model.getLocation().getX();
        double dz = viewerLocation.getZ() - model.getLocation().getZ();
        if (dx * dx + dz * dz > 1.0E-6) {
            model.setRotation((float) Math.toDegrees(Math.atan2(-dx, dz)), 0.0f);
        }
    }

    public boolean updateModelGlow(Grave grave, boolean glowing, org.bukkit.Color color, Location viewerLocation) {
        Entity model = findModelEntity(grave);
        if (model == null || model.isDead()) return false;

        if (viewerLocation != null && viewerLocation.getWorld() != null
                && viewerLocation.getWorld().getUID().equals(model.getWorld().getUID())) {
            double dx = viewerLocation.getX() - model.getLocation().getX();
            double dz = viewerLocation.getZ() - model.getLocation().getZ();
            if (dx * dx + dz * dz > 1.0E-6) {
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                model.setRotation(yaw, 0.0f);
            }
        }

        if (model instanceof Display display) {
            display.setGlowColorOverride(color);
        }
        model.setGlowing(glowing);
        return true;
    }

    public ItemDisplay createGlowingHeadDisplay(Grave grave) {
        Location location = grave.getGravesConfig().getLocation().getBlock().getLocation().add(0.5, 0.55, 0.5);
        return createPlayerHeadDisplay(location, grave, 0.8f, true);
    }

    private ItemDisplay createPlayerHeadDisplay(Location location, Grave grave, float headScale, boolean glowing) {
        ItemStack head = createPlayerHeadItem(grave);
        ItemDisplay display = location.getWorld().spawn(location, ItemDisplay.class, entity -> {
            entity.setItemStack(head);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.HEAD);
            entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(headScale, headScale, headScale), new Quaternionf()));
            entity.setBillboard(Display.Billboard.VERTICAL);
            entity.setDisplayWidth(0.75f);
            entity.setDisplayHeight(0.75f);
            entity.setViewRange(plugin.getConfigFile().getGlowingEffectViewRange());
            entity.setBrightness(brightness());
            entity.setGlowColorOverride(plugin.getConfigFile().getGlowingEffectColor());
            entity.setGlowing(glowing);
            entity.setPersistent(true);
            entity.setInvulnerable(false);
        });
        return display;
    }

    private ItemStack createPlayerHeadItem(Grave grave) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(grave.getGravesConfig().getUuid()));
            head.setItemMeta(meta);
        }
        return head;
    }

    public ItemDisplay findGlowingHeadDisplay(Grave grave) {
        UUID storedUuid = grave.getGravesConfig().getHeadDisplayUUID();
        if (storedUuid != null) {
            Entity stored = Bukkit.getEntity(storedUuid);
            if (stored instanceof ItemDisplay display && !display.isDead()
                    && isMarked(display, GLOW_HEAD_MARKER)) {
                return display;
            }
        }

        Location location = grave.getGravesConfig().getLocation();
        for (Entity entity : location.getWorld().getNearbyEntities(location, 1.5, 2.5, 1.5)) {
            if (entity instanceof ItemDisplay display && isMarked(display, GLOW_HEAD_MARKER) &&
                    belongsToGrave(display, grave)) {
                return display;
            }
        }
        return null;
    }

    public void removeGlowingHeadDisplay(Grave grave) {
        ItemDisplay display = findGlowingHeadDisplay(grave);
        if (display != null && !display.isDead()) display.remove();
        grave.getGravesConfig().setHeadDisplayUUID(null);
    }

    public void refreshGlowingHeadDisplay(ItemDisplay display) {
        if (display == null || display.isDead()) return;
        display.setViewRange(plugin.getConfigFile().getGlowingEffectViewRange());
        display.setBrightness(brightness());
        display.setGlowColorOverride(plugin.getConfigFile().getGlowingEffectColor());
    }

    private Display.Brightness brightness() {
        return new Display.Brightness(plugin.getConfigFile().getGlowingEffectBlockBrightness(),
                plugin.getConfigFile().getGlowingEffectSkyBrightness());
    }

    private void applyEquipment(EntityEquipment equipment, Grave grave) {
        if (equipment == null) return;
        var config = plugin.getConfigFile();
        HashMap<Integer, ItemStack> items = grave.getGravesConfig().getItems();
        boolean armorEnabled = config.isDisplayEntityShowArmor();
        equipment.setHelmet(copyIfEnabled(items.get(-1), armorEnabled && config.isDisplayEntityShowHelmet()));
        equipment.setChestplate(copyIfEnabled(items.get(-2), armorEnabled && config.isDisplayEntityShowChestplate()));
        equipment.setLeggings(copyIfEnabled(items.get(-3), armorEnabled && config.isDisplayEntityShowLeggings()));
        equipment.setBoots(copyIfEnabled(items.get(-4), armorEnabled && config.isDisplayEntityShowBoots()));
        int heldSlot = grave.getGravesConfig().getMainHandSlot();
        ItemStack heldItem = heldSlot >= 0 && heldSlot <= 8 ? items.get(heldSlot) : null;
        equipment.setItemInMainHand(config.isDisplayEntityShowMainHand() ? copyIfEnabled(heldItem, true) : null);
        equipment.setItemInOffHand(copyIfEnabled(items.get(-5), config.isDisplayEntityShowOffHand()));
    }

    private ItemStack copyIfEnabled(ItemStack item, boolean enabled) {
        return enabled && item != null && !item.getType().isAir() ? item.clone() : null;
    }

    private void setNoEquipmentDrops(EntityEquipment equipment) {
        if (equipment == null) return;
        equipment.setHelmetDropChance(0.0f);
        equipment.setChestplateDropChance(0.0f);
        equipment.setLeggingsDropChance(0.0f);
        equipment.setBootsDropChance(0.0f);
        equipment.setItemInMainHandDropChance(0.0f);
        equipment.setItemInOffHandDropChance(0.0f);
    }

    private boolean isModelDisplay(Entity entity) {
        return entity instanceof ItemDisplay || isMannequinEntity(entity);
    }

    private boolean isMannequinEntity(Entity entity) {
        return entity != null && MANNEQUIN_ENTITY_TYPE.equals(entity.getType().name());
    }

    private boolean isMarked(Entity entity, int role) {
        Integer marker = entity.getPersistentDataContainer().get(plugin.getKey(), PersistentDataType.INTEGER);
        return marker != null && marker == role;
    }

    private void markEntity(Entity entity, Grave grave, int role) {
        entity.getPersistentDataContainer().set(plugin.getKey(), PersistentDataType.INTEGER, role);
        entity.getPersistentDataContainer().set(graveIdentityKey, PersistentDataType.STRING, graveIdentity(grave));
    }

    private boolean belongsToGrave(Entity entity, Grave grave) {
        String storedIdentity = entity.getPersistentDataContainer().get(graveIdentityKey, PersistentDataType.STRING);
        return storedIdentity != null && storedIdentity.equals(graveIdentity(grave));
    }

    private String graveIdentity(Grave grave) {
        var record = grave.getGravesConfig();
        Location location = record.getLocation();
        return location.getWorld().getUID() + ":" + location.getBlockX() + ":" + location.getBlockY()
                + ":" + location.getBlockZ() + ":" + record.getUuid();
    }
    private void setAllSkinParts(Entity mannequin) throws ReflectiveOperationException {
        Class<?> skinParts = Class.forName("com.destroystokyo.paper.SkinParts");
        Object allParts = skinParts.getMethod("allParts").invoke(null);
        Class<?> mannequinApi = Class.forName("org.bukkit.entity.Mannequin");
        invoke(mannequinApi, mannequin, "setSkinParts", new Class<?>[] { skinParts }, allParts);
    }

    private void setMannequinProfileSafely(Entity mannequin, Object profile, String playerName) {
        try {
            setMannequinProfile(mannequin, profile);
        } catch (ReflectiveOperationException error) {
            plugin.debug("Could not update the skin for " + playerName + ": " + error.getMessage());
        }
    }

    private void setMannequinProfile(Entity mannequin, Object profile) throws ReflectiveOperationException {
        Class<?> resolvableProfile = Class.forName("io.papermc.paper.datacomponent.item.ResolvableProfile");
        Class<?> paperProfile = Class.forName("com.destroystokyo.paper.profile.PlayerProfile");
        Object wrappedProfile = resolvableProfile.getMethod("resolvableProfile", paperProfile).invoke(null, profile);
        Class<?> mannequinApi = Class.forName("org.bukkit.entity.Mannequin");
        invoke(mannequinApi, mannequin, "setProfile", new Class<?>[] { resolvableProfile }, wrappedProfile);
    }
    private Object invoke(Class<?> apiType, Object target, String methodName, Class<?>[] parameterTypes,
            Object... arguments) throws ReflectiveOperationException {
        Method method = apiType.getMethod(methodName, parameterTypes);
        return method.invoke(target, arguments);
    }
}
