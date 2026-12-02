package com.dustynora.bettergraves.config.annotation;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.FIELD) public @interface ConfigDataListString {String path();String fallbackPath() default "";}
