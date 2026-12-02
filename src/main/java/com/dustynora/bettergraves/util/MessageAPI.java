package com.dustynora.bettergraves.util;
import java.util.Map;
import org.bukkit.ChatColor;
/** Color and placeholder helpers implemented on Bukkit APIs. */
public final class MessageAPI {
 private MessageAPI() {}
 public static String colorize(String text) { return text == null ? "" : ChatColor.translateAlternateColorCodes('&', text); }
 public static String replacePlaceHolder(String text,String key,String value) { if(text==null||key==null)return text;String v=value==null?"":value;return text.replace("%"+key+"%",v).replace("{"+key+"}",v); }
 public static String replacePlaceHolder(String text,Map<String,String> values) { String result=text==null?"":text;if(values!=null)for(var e:values.entrySet())result=replacePlaceHolder(result,e.getKey(),e.getValue());return result; }
 public static boolean startsWithIgnoreCase(String value,String prefix) { return value!=null&&prefix!=null&&value.regionMatches(true,0,prefix,0,prefix.length()); }
}
