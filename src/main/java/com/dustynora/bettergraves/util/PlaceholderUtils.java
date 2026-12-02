package com.dustynora.bettergraves.util;
import java.util.Map;
public final class PlaceholderUtils { private PlaceholderUtils() {} public static String replacePlaceHolder(String input,Map<String,String> values){return MessageAPI.replacePlaceHolder(input,values);} }
