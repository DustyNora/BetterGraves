package com.dustynora.bettergraves.ui;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import com.dustynora.bettergraves.util.ItemBuilder;

public abstract class BInventoryButton {
    private final ItemStack item;
    private final Map<String,Object> data = new HashMap<>();
    protected BInventoryButton(ItemStack item) { this.item = item == null ? null : item.clone(); }
    protected BInventoryButton(ItemBuilder item) { this(item == null ? null : item.toItemStack()); }
    public ItemStack getItem() { return item == null ? null : item.clone(); }
    public BInventoryButton addData(String key,Object value) { data.put(key,value); return this; }
    public Object getData(String key) { return data.get(key); }
    public abstract void onClick(ClickEvent event);
    public static final class ClickEvent {
        private final HumanEntity who;
        private final ClickType click;
        public ClickEvent(HumanEntity who,ClickType click) { this.who=who;this.click=click; }
        public HumanEntity getWhoClicked() { return who; }
        public Player getPlayer() { return who instanceof Player p ? p : null; }
        public ClickType getClick() { return click; }
        public ClickType getClickType() { return click; }
    }
}
