package com.dustynora.bettergraves.ui;
import java.util.HashMap;import java.util.Map;
import org.bukkit.Bukkit;import org.bukkit.entity.Player;import org.bukkit.event.inventory.InventoryClickEvent;import org.bukkit.inventory.Inventory;import org.bukkit.inventory.InventoryHolder;
/** Lightweight click-safe Bukkit inventory menu. */
public final class BInventory implements InventoryHolder {
 private final Inventory inventory;private final Map<Integer,BInventoryButton> buttons=new HashMap<>();private int nextSlot;
 public BInventory(String title){this.inventory=Bukkit.createInventory(this,54,title);}
 public void addButton(int slot,BInventoryButton button){if(slot<0||slot>=inventory.getSize())return;buttons.put(slot,button);inventory.setItem(slot,button.getItem());nextSlot=Math.max(nextSlot,slot+1);}
 public void addButton(BInventoryButton button){while(nextSlot<inventory.getSize()&&buttons.containsKey(nextSlot))nextSlot++;if(nextSlot<inventory.getSize())addButton(nextSlot,button);}
 public void openInventory(Player player){player.openInventory(inventory);}
 @Override public Inventory getInventory(){return inventory;}
 public boolean handleClick(InventoryClickEvent event){if(event.getView().getTopInventory()!=inventory)return false;event.setCancelled(true);if(event.getClickedInventory()!=inventory)return true;BInventoryButton b=buttons.get(event.getSlot());if(b!=null)b.onClick(new BInventoryButton.ClickEvent(event.getWhoClicked(),event.getClick()));return true;}
}
