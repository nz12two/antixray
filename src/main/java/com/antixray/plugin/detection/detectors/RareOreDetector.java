package com.antixray.plugin.detection.detectors;

import com.antixray.plugin.detection.Detector;
import com.antixray.plugin.detection.result.DetectionResult;
import com.antixray.plugin.model.MiningEvent;
import com.antixray.plugin.model.PlayerData;

import java.util.Deque;

public class RareOreDetector extends Detector {
    private static final int MIN_EVENTS = 100;

    public RareOreDetector() {
        super("RareOreDetector", "Detects when a player finds rare ores (diamond, emerald, ancient debris) at an abnormal rate");
    }

    @Override
    public DetectionResult analyze(PlayerData data) {
        Deque<MiningEvent> events = data.getRecentEvents();
        if (events.size() < MIN_EVENTS) return null;

        int totalRareOres = 0;
        int totalOres = 0;

        for (MiningEvent event : events) {
            if (!isOre(event.getBlockType())) continue;
            totalOres++;
            String name = event.getBlockType().name();
            if (name.contains("DIAMOND") || name.contains("EMERALD")
                    || name.contains("ANCIENT_DEBRIS")) {
                totalRareOres++;
            }
        }


        // Denominador: BLOCOS quebrados, nao minerios encontrados.
        //
        // Medido 2026-10-13 no harness, 4 rodadas acumuladas de cada conduta:
        //   honesto  16 raros em 1811 blocos = 0,9%
        //   xray    104 raros em  359 blocos = 29%
        //
        // A versao anterior dividia raros por minerios (raro entre minerio) e
        // isso premiava quem minerava pouco: 3 diamantes em 1811 blocos dava
        // 0,03, e o mesmo diamante em 20 blocos dava 0,15. O detector dava mais
        // nota a quem quase nao minerou. Raro se mede por bloco quebrado.
        //
        // O piso e 5% de blocos raros, contra ~0,1% do vanilla para diamante e
        // esmeralda: 50x a taxa normal. Abaixo disso o detector nao afirma nada,
        // o que importa porque o honesto fica em 0,9% e nao pode ser acusado
        // por um sinal de rendimento. A confianca cresce com o numero de blocos
        // raros observados, para que 3 nao tenham o mesmo peso de 100.
        int blocosNaJanela = Math.max(1, events.size());
        double taxaRaro = (double) totalRareOres / blocosNaJanela;
        final double PISO_TAXA_RARO = 0.05;

        java.util.logging.Logger.getLogger("AntiXray").info(String.format(
                "[RareOre] eventos=%d raros=%d taxa=%.4f piso=%.2f -> %s",
                blocosNaJanela, totalRareOres, taxaRaro, PISO_TAXA_RARO,
                (taxaRaro > PISO_TAXA_RARO && totalRareOres >= 3) ? "DISPARA" : "silencioso"));

        if (taxaRaro > PISO_TAXA_RARO && totalRareOres >= 3) {
            double score = Math.min(100, (taxaRaro / PISO_TAXA_RARO) * 40);
            double confidence = Math.min(100, (double) totalRareOres * 8);

            return new DetectionResult.Builder()
                    .detectorName(getName())
                    .score(score)
                    .confidence(confidence)
                    .reason(String.format(
                            "Rare ore rate: %.1f%% of blocks (%.0fx floor), %d rare in %d blocks",
                            taxaRaro * 100, taxaRaro / PISO_TAXA_RARO, totalRareOres, blocosNaJanela))
                    .addEvidence("Rare ores: " + totalRareOres + " in " + blocosNaJanela + " blocks")
                    .addEvidence(String.format("Rate: %.4f (floor %.2f)", taxaRaro, PISO_TAXA_RARO))
                    .addEvidence("All ores in window: " + totalOres)
                    .build();
        }

        return null;
    }

    private boolean isOre(org.bukkit.Material material) {
        return material.name().endsWith("_ORE");
    }
}
