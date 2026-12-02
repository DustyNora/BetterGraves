package com.dustynora.bettergraves.util;
import java.util.Map;import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.block.Block;import org.bukkit.entity.Entity;
/** Runtime-only location metadata rebuilt from persisted grave records during startup. */
public final class MiscUtils {
 private static final MiscUtils INSTANCE=new MiscUtils();private final Map<String,Object> blocks=new ConcurrentHashMap<>();private MiscUtils(){}
 public static MiscUtils getInstance(){return INSTANCE;}
 private String key(Block b,String name){return b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ()+":"+name;}
 public void setBlockMeta(Block b,String name,Object value){if(b!=null&&name!=null&&value!=null)blocks.put(key(b,name),value);}
 public Object getBlockMeta(Block b,String name){return b==null||name==null?null:blocks.get(key(b,name));}
 public void removeBlockMeta(Block b,String name){if(b!=null&&name!=null)blocks.remove(key(b,name));}
 /** Entity identity is persisted in GravesConfig; no volatile metadata is needed. */
 public void setEntityMeta(Entity entity,String name,Object value){}
}
