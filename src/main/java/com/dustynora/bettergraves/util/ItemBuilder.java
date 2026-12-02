package com.dustynora.bettergraves.util;
import java.util.ArrayList;import java.util.List;import java.util.Locale;
import org.bukkit.Material;import org.bukkit.OfflinePlayer;import org.bukkit.inventory.ItemStack;import org.bukkit.inventory.meta.ItemMeta;import org.bukkit.inventory.meta.SkullMeta;
/** Minimal fluent ItemStack builder used by grave menus. */
public final class ItemBuilder {
 private final ItemStack item;
 public ItemBuilder(Material material){this.item=new ItemStack(material);}
 public ItemBuilder(String material){this(Material.valueOf(material.trim().toUpperCase(Locale.ROOT)));}
 public ItemBuilder(ItemStack source){this.item=source.clone();}
 public ItemBuilder setName(String name){ItemMeta m=item.getItemMeta();if(m!=null){m.setDisplayName(MessageAPI.colorize(name));item.setItemMeta(m);}return this;}
 public ItemBuilder addLoreLine(String line){ItemMeta m=item.getItemMeta();if(m!=null){List<String> lore=m.hasLore()?new ArrayList<>(m.getLore()):new ArrayList<>();lore.add(MessageAPI.colorize(line));m.setLore(lore);item.setItemMeta(m);}return this;}
 public ItemBuilder setSkullOwner(OfflinePlayer owner){if(item.getItemMeta() instanceof SkullMeta m){m.setOwningPlayer(owner);item.setItemMeta(m);}return this;}
 public ItemStack toItemStack(){return item.clone();}
}
