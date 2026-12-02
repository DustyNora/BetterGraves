package com.dustynora.bettergraves.config.annotation;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.FIELD) public @interface ConfigDataBoolean {String path();String fallbackPath() default "";}
