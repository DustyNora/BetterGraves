package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.junit.jupiter.api.Test;
import com.dustynora.bettergraves.storage.InventorySerializer;

class InventorySerializerTest {
    @Test void versionedEncodingRetainsAllExactSlots() throws Exception {
        HashMap<Integer,ItemStack> items=new HashMap<>();
        items.put(0,null);
        items.put(31,null);
        items.put(-1,null);
        items.put(-5,null);
        HashMap<Integer,ItemStack> decoded=InventorySerializer.decode(InventorySerializer.encode(items));
        assertEquals(items.keySet(),decoded.keySet());
        for(Map.Entry<Integer,ItemStack> entry:items.entrySet())assertNull(decoded.get(entry.getKey()));
    }

    @Test void unsupportedInventoryVersionIsRejected() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (BukkitObjectOutputStream out = new BukkitObjectOutputStream(bytes)) {
            out.writeInt(3);
        }
        String encoded = java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        assertThrows(java.io.IOException.class, () -> InventorySerializer.decode(encoded));
    }

    @Test void malformedInventoryIsRejectedInsteadOfReturningAnEmptyMap(){
        assertThrows(java.io.IOException.class,()->InventorySerializer.decode("not-base64"));
        assertThrows(java.io.IOException.class,()->InventorySerializer.decode(java.util.Base64.getEncoder().encodeToString(new byte[]{1,2,3,4})));
    }
}


