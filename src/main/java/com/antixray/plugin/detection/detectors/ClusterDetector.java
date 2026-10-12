package com.antixray.plugin.detection.detectors;

import com.antixray.plugin.detection.Detector;
import com.antixray.plugin.detection.result.DetectionResult;
import com.antixray.plugin.model.MiningEvent;
import com.antixray.plugin.model.PlayerData;
import org.bukkit.Location;

import java.util.*;

public class ClusterDetector extends Detector {
    private static final int MIN_EVENTS = 50;
    private static final double CLUSTER_RADIUS = 8.0;
    /** Pares examinados abaixo disso não dizem nada sobre o padrão do jogador. */
    private static final int MIN_PAIRS = 10;
    /**
     * Fração dos pares de minério que precisam estar dentro de {@link #CLUSTER_RADIUS}.
     * Mining legítimo espalha as descobertas; 0.6 significa que a maioria dos pares
     * é vizinha, o que não acontece por acaso.
     */
    private static final double CLUSTER_DENSITY_THRESHOLD = 0.6;

    public ClusterDetector() {
        super("ClusterDetector", "Detects unnatural clustering of rare ore discoveries within small areas");
    }

    @Override
    public DetectionResult analyze(PlayerData data) {
        List<Location> path = data.getMiningPath();
        if (path.size() < MIN_EVENTS) return null;

        Deque<MiningEvent> events = data.getRecentEvents();
        Map<String, List<Location>> oreLocations = new HashMap<>();

        for (MiningEvent event : events) {
            if (!isTrackedOre(event.getBlockType())) continue;
            String type = event.getBlockType().name();
            oreLocations.computeIfAbsent(type, k -> new ArrayList<>()).add(event.getLocation());
        }

        int tightClusters = 0;
        int totalPairs = 0;

        for (List<Location> locations : oreLocations.values()) {
            if (locations.size() < 2) continue;

            for (int i = 0; i < locations.size(); i++) {
                for (int j = i + 1; j < locations.size(); j++) {
                    totalPairs++;
                    double dist = locations.get(i).distance(locations.get(j));
                    if (dist < CLUSTER_RADIUS) {
                        tightClusters++;
                    }
                }
            }
        }

        // O denominador antigo era o número de TIPOS de minério, não de pares:
        // um jogador que só acha diamante gerava razão 190/1 = 190 e travava no
        // teto de 100. Agora a razão é densidade de pares e vive em 0..1.
        if (totalPairs < MIN_PAIRS) return null;
        double clusterDensity = (double) tightClusters / totalPairs;

        if (clusterDensity > CLUSTER_DENSITY_THRESHOLD) {
            double score = Math.min(100, clusterDensity * 100);
            double confidence = Math.min(100, tightClusters * 5);

            return new DetectionResult.Builder()
                    .detectorName(getName())
                    .score(score)
                    .confidence(confidence)
                    .reason(String.format("Ore clustering: %d/%d ore pairs within %.0f blocks (%.0f%% dense)",
                            tightClusters, totalPairs, CLUSTER_RADIUS, clusterDensity * 100))
                    .addEvidence("Tight pairs: " + tightClusters)
                    .addEvidence("Pairs examined: " + totalPairs)
                    .addEvidence("Cluster density: " + String.format("%.0f%%", clusterDensity * 100))
                    .build();
        }

        return null;
    }

    private boolean isTrackedOre(org.bukkit.Material material) {
        if (!material.name().endsWith("_ORE")) return false;
        String name = material.name();
        return name.contains("DIAMOND") || name.contains("EMERALD") || name.contains("ANCIENT_DEBRIS");
    }
}
