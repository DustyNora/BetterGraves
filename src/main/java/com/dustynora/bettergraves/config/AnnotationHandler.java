package com.dustynora.bettergraves.config;

import java.lang.reflect.Field;

import org.bukkit.configuration.file.FileConfiguration;

import com.dustynora.bettergraves.config.annotation.ConfigDataBoolean;
import com.dustynora.bettergraves.config.annotation.ConfigDataInt;
import com.dustynora.bettergraves.config.annotation.ConfigDataListString;
import com.dustynora.bettergraves.config.annotation.ConfigDataParsedDuration;
import com.dustynora.bettergraves.config.annotation.ConfigDataString;
import com.dustynora.bettergraves.util.ParsedDuration;

/** Loads typed fields from the current BetterGraves YAML configuration. */
public final class AnnotationHandler {
    public void load(FileConfiguration yaml, Object target) {
        for (Field field : target.getClass().getDeclaredFields()) {
            String path;
            String fallbackPath;
            Object value = null;

            if (field.isAnnotationPresent(ConfigDataBoolean.class)) {
                ConfigDataBoolean setting = field.getAnnotation(ConfigDataBoolean.class);
                path = setting.path();
                fallbackPath = setting.fallbackPath();
                if (isSet(yaml, path, fallbackPath)) value = yaml.getBoolean(selectedPath(yaml, path, fallbackPath));
            } else if (field.isAnnotationPresent(ConfigDataInt.class)) {
                ConfigDataInt setting = field.getAnnotation(ConfigDataInt.class);
                path = setting.path();
                fallbackPath = setting.fallbackPath();
                if (isSet(yaml, path, fallbackPath)) value = yaml.getInt(selectedPath(yaml, path, fallbackPath));
            } else if (field.isAnnotationPresent(ConfigDataString.class)) {
                ConfigDataString setting = field.getAnnotation(ConfigDataString.class);
                path = setting.path();
                fallbackPath = setting.fallbackPath();
                if (isSet(yaml, path, fallbackPath)) value = yaml.getString(selectedPath(yaml, path, fallbackPath));
            } else if (field.isAnnotationPresent(ConfigDataListString.class)) {
                ConfigDataListString setting = field.getAnnotation(ConfigDataListString.class);
                path = setting.path();
                fallbackPath = setting.fallbackPath();
                if (isSet(yaml, path, fallbackPath)) value = yaml.getStringList(selectedPath(yaml, path, fallbackPath));
            } else if (field.isAnnotationPresent(ConfigDataParsedDuration.class)) {
                ConfigDataParsedDuration setting = field.getAnnotation(ConfigDataParsedDuration.class);
                path = setting.path();
                fallbackPath = setting.fallbackPath();
                if (isSet(yaml, path, fallbackPath)) {
                    Object raw = yaml.get(selectedPath(yaml, path, fallbackPath));
                    value = ParsedDuration.parse(raw == null ? "" : raw.toString());
                }
            }

            if (value != null) {
                try {
                    field.setAccessible(true);
                    field.set(target, value);
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("Failed to load config field " + field.getName(), error);
                }
            }
        }
    }

    private boolean isSet(FileConfiguration yaml, String path, String fallbackPath) {
        return yaml.isSet(path) || (!fallbackPath.isBlank() && yaml.isSet(fallbackPath));
    }

    private String selectedPath(FileConfiguration yaml, String path, String fallbackPath) {
        return yaml.isSet(path) || fallbackPath.isBlank() ? path : fallbackPath;
    }
}
