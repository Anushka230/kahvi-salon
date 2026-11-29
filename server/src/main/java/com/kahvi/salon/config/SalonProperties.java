package com.kahvi.salon.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;
import java.util.List;

/** Typed view of the {@code salon.*} configuration block. */
@ConfigurationProperties(prefix = "salon")
public record SalonProperties(String name, ZoneId timezone, Cors cors) {

    public record Cors(List<String> allowedOrigins) { }
}
