package com.ultikits.plugins.chat.config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.jar.JarFile;

public final class ConfigTextDefaults {
    static final List<String> LANGUAGES = List.of("en", "zh");
    private static final Map<String, Map<String, String>> HISTORICAL = Map.of("en", read("en"), "zh", read("zh"));

    private ConfigTextDefaults() {
    }

    public static boolean isBuiltIn(String key, Object value, Object original) {
        if (value == null || value.equals(original)) {
            return true;
        }
        for (Map<String, String> catalogue : HISTORICAL.values()) {
            String historical = catalogue.get(key);
            if (historical != null && value.equals(original instanceof List<?> ? Arrays.asList(historical.split("\n", -1)) : historical)) {
                return true;
            }
        }
        return false;
    }

    static String historical(String key, String language) {
        return HISTORICAL.getOrDefault(language, Map.of()).get(key);
    }

    private static Map<String, String> read(String language) {
        String resource = "config-text/" + language + ".json";
        try {
            Path location = Path.of(ConfigTextDefaults.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            String json;
            if (Files.isDirectory(location)) {
                json = Files.readString(location.resolve(resource));
            } else {
                try (var jar = new JarFile(location.toFile()); var stream = jar.getInputStream(jar.getJarEntry(resource))) {
                    json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
            return Map.copyOf(new Gson().fromJson(json, new TypeToken<Map<String, String>>() {}));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read historical configuration text: " + resource, e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Cannot locate the UltiChat JAR", e);
        }
    }
}
