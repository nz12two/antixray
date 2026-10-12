package com.antixray.plugin.detection;

import java.util.UUID;

public class DetectorState {
    /** Janela da detecção, em ms. Também governa a taxa de decaimento. */
    static final long WINDOW_MS = 30_000L;
    /** Fração da suspeita perdida a cada janela inteira de inatividade. */
    private static final double DECAY_PER_WINDOW = 1.0 / 3.0;

    private final UUID playerId;
    private final String detectorName;
    private double accumulatedSuspicion;
    private int triggerCount;
    private double peakScore;
    private long firstTriggerTime;
    private long lastTriggerTime;
    private int windowCount;

    public DetectorState(UUID playerId, String detectorName) {
        this.playerId = playerId;
        this.detectorName = detectorName;
        this.firstTriggerTime = System.currentTimeMillis();
        this.lastTriggerTime = this.firstTriggerTime;
    }

    public void recordTrigger(double score, long now) {
        long elapsed = now - lastTriggerTime;
        if (elapsed > WINDOW_MS) {
            accumulatedSuspicion = 0;
            windowCount = 0;
        } else if (elapsed > 0 && windowCount > 0) {
            // Sem decaimento a suspeita só sobe dentro da janela: um detector que
            // dispara várias vezes fica travado no teto de 100 até o reset de 30s.
            // A suspeita decai na proporção do tempo em que não houve trigger.
            accumulatedSuspicion *= 1.0 - (elapsed / (double) WINDOW_MS) * DECAY_PER_WINDOW;
        }
        accumulatedSuspicion += score;
        triggerCount++;
        windowCount++;
        peakScore = Math.max(peakScore, score);
        lastTriggerTime = now;
    }

    public double getAccumulatedSuspicion() { return Math.min(100, accumulatedSuspicion); }
    public int getTriggerCount() { return triggerCount; }
    public int getWindowCount() { return windowCount; }
    public double getPeakScore() { return peakScore; }
    public String getDetectorName() { return detectorName; }
    public UUID getPlayerId() { return playerId; }

    public boolean isActive(long now) {
        return (now - lastTriggerTime) < WINDOW_MS;
    }

    public void reset() {
        accumulatedSuspicion = 0;
        triggerCount = 0;
        windowCount = 0;
        peakScore = 0;
    }
}
