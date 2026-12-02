package com.dustynora.bettergraves.ui;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public final class BInventoryListener implements Listener {
 @EventHandler public void onClick(InventoryClickEvent event){
  if(event.getView().getTopInventory().getHolder() instanceof BInventory menu)menu.handleClick(event);
 }
 @EventHandler public void onDrag(InventoryDragEvent event){
  if(event.getView().getTopInventory().getHolder() instanceof BInventory)event.setCancelled(true);
 }
}
