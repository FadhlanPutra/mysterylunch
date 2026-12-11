package com.lann.mysterylunch;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

/** config/mysterylunch.json. Chance = effect weight / total weight. */
public final class LunchConfig {
    private final Map<Outcome, Double> weights;

    private LunchConfig(Map<Outcome, Double> weights) {
        this.weights = weights;
    }

    static LunchConfig load() {
        return load(FabricLoader.getInstance().getConfigDir().resolve("mysterylunch.json"));
    }

    static LunchConfig load(Path path) {
        Map<Outcome, Double> weights = defaults();
        try {
            if (Files.notExists(path)) {
                save(path, weights);
            } else {
                read(path, weights);
            }
        } catch (IOException | RuntimeException e) {
            // The player's file is not overwritten so it can be fixed.
            MysteryLunch.LOGGER.warn("Failed to read {}, using default weights", path, e);
            weights = defaults();
        }

        double total = total(weights);
        if (!(total > 0) || Double.isInfinite(total)) {
            MysteryLunch.LOGGER.warn("Invalid total weight ({}), using default weights", total);
            weights = defaults();
            total = total(weights);
        }
        for (Map.Entry<Outcome, Double> e : weights.entrySet()) {
            MysteryLunch.LOGGER.info("Chance of {}: {}%", e.getKey().key(),
                    String.format("%.2f", e.getValue() / total * 100));
        }
        return new LunchConfig(weights);
    }

    double weight(Outcome outcome) {
        return weights.get(outcome);
    }

    /** Random in the range [0, 1). */
    Outcome roll(double random) {
        double target = random * total(weights);
        Outcome last = Outcome.POISON;
        for (Map.Entry<Outcome, Double> e : weights.entrySet()) {
            if (e.getValue() <= 0) continue;
            last = e.getKey();
            target -= e.getValue();
            if (target < 0) return last;
        }
        return last; // guard against floating-point rounding
    }

    private static void read(Path path, Map<Outcome, Double> weights) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(path))
                .getAsJsonObject().getAsJsonObject("weights");
        for (String name : json.keySet()) {
            if (weights.keySet().stream().noneMatch(o -> o.key().equals(name))) {
                MysteryLunch.LOGGER.warn("Unknown effect in config: {}", name);
            }
        }
        for (Outcome outcome : Outcome.values()) {
            if (!json.has(outcome.key())) {
                MysteryLunch.LOGGER.warn("{} is missing from config, using default", outcome.key());
                continue;
            }
            double value = json.get(outcome.key()).getAsDouble();
            if (!(value >= 0) || Double.isInfinite(value)) {
                MysteryLunch.LOGGER.warn("Weight for {} is invalid ({}), treating as 0", outcome.key(), value);
                value = 0;
            }
            weights.put(outcome, value);
        }
    }

    private static void save(Path path, Map<Outcome, Double> weights) throws IOException {
        JsonObject inner = new JsonObject();
        weights.forEach((outcome, weight) -> inner.addProperty(outcome.key(), weight));
        JsonObject root = new JsonObject();
        root.add("weights", inner);
        Files.createDirectories(path.getParent());
        Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(root));
    }

    private static Map<Outcome, Double> defaults() {
        Map<Outcome, Double> map = new EnumMap<>(Outcome.class);
        for (Outcome outcome : Outcome.values()) map.put(outcome, outcome.defaultWeight);
        return map;
    }

    private static double total(Map<Outcome, Double> weights) {
        return weights.values().stream().mapToDouble(Double::doubleValue).sum();
    }
}
