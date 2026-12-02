package com.dustynora.bettergraves.storage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

/**
 * Utility to serialize and deserialize a map of inventory slots to {@link ItemStack}s.
 *
 * <p>The array index used when encoding corresponds to the original slot number
 * (0�35 for the main inventory and negative values for armour/off?hand).  Empty slots
 * are represented as {@code null} entries and are omitted when deserializing.</p>
 */
public final class InventorySerializer {

    /**
     * Encodes a map of slot indices and items into a Base64 string.
     *
     * @param items map of slot index to {@code ItemStack}; may be empty
     * @return Base64 string representing the items in slot order
     * @throws IOException if writing fails
     */
    private static final int FORMAT_MAGIC = 0x42475231; // BGR1
    private static final int MAX_ITEM_ENTRIES = 1024;

    /** New versioned format stores the real slot key, including armor/offhand slots. */
    public static String encode(HashMap<Integer, ItemStack> items) throws IOException {
        if (items == null) items = new HashMap<>();
        if (items.size() > MAX_ITEM_ENTRIES) throw new IOException("Too many grave item entries");
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             BukkitObjectOutputStream output = new BukkitObjectOutputStream(bytes)) {
            output.writeInt(FORMAT_MAGIC);
            output.writeInt(items.size());
            for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
                output.writeInt(entry.getKey());
                output.writeObject(entry.getValue() == null ? null : entry.getValue().clone());
            }
            output.flush();
            return java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        }
    }

    /** Decodes the versioned BetterGraves v1 inventory format. */
    public static HashMap<Integer, ItemStack> decode(String data) throws IOException {
        if (data == null || data.isBlank()) return new HashMap<>();
        byte[] bytes;
        try { bytes = java.util.Base64.getDecoder().decode(data); }
        catch (IllegalArgumentException error) { throw new IOException("Invalid Base64 grave inventory", error); }
        try (ByteArrayInputStream inputBytes = new ByteArrayInputStream(bytes);
             BukkitObjectInputStream input = new BukkitObjectInputStream(inputBytes)) {
            int header = input.readInt();
            if (header != FORMAT_MAGIC) throw new IOException("Unsupported grave inventory format");
            HashMap<Integer, ItemStack> items = new HashMap<>();
            int count = input.readInt();
            if (count < 0 || count > MAX_ITEM_ENTRIES) throw new IOException("Invalid grave item entry count: " + count);
            for (int i = 0; i < count; i++) {
                int slot = input.readInt();
                Object raw = input.readObject();
                if (raw != null && !(raw instanceof ItemStack)) throw new IOException("Invalid item at grave slot " + slot);
                items.put(slot, (ItemStack) raw);
            }
            return items;
        } catch (ClassNotFoundException error) {
            throw new IOException("Could not read inventory data", error);
        }
    }

    // Prevent instantiation
    private InventorySerializer() {
    }
}