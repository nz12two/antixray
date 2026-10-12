package com.antixray.plugin.model;

import org.bukkit.Location;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Trava o contrato de concorrência do {@link PlayerData}.
 *
 * Regressão que motivou o teste: getMiningPath() devolvia a lista viva. O tier
 * HEAVY do pipeline itera esse getter em thread do ForkJoinPool
 * (DetectorPipeline usa CompletableFuture.supplyAsync) enquanto a main thread
 * chama addPathLocation() — ConcurrentModificationException em produção.
 */
class PlayerDataConcurrencyTest {

    private static PlayerData newData() {
        return new PlayerData(UUID.nameUUIDFromBytes("concurrency".getBytes()), "Tester");
    }

    private static Location loc(int i) {
        return new Location(null, i, 64, i);
    }

    @Test
    @Timeout(20)
    @DisplayName("iterar o caminho enquanto outra thread escreve não estoura ConcurrentModificationException")
    void iterarDuranteEscritaNaoQuebra() throws Exception {
        PlayerData data = newData();
        for (int i = 0; i < 400; i++) data.addPathLocation(loc(i));

        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread writer = new Thread(() -> {
            await(start);
            try {
                for (int i = 0; i < 20_000; i++) data.addPathLocation(loc(i));
            } catch (Throwable t) { failure.compareAndSet(null, t); }
        });
        Thread reader = new Thread(() -> {
            await(start);
            try {
                for (int i = 0; i < 20_000; i++) {
                    List<Location> path = data.getMiningPath();
                    int seen = 0;
                    for (Location ignored : path) seen++;
                    if (seen > 500) throw new AssertionError("snapshot maior que o limite: " + seen);
                }
            } catch (Throwable t) { failure.compareAndSet(null, t); }
        });

        writer.start(); reader.start();
        start.countDown();
        writer.join(); reader.join();

        if (failure.get() != null) throw new AssertionError("falha concorrente", failure.get());
    }

    @Test
    @DisplayName("getMiningPath devolve cópia, não a lista viva")
    void devolveCopia() {
        PlayerData data = newData();
        data.addPathLocation(loc(1));
        List<Location> snapshot = data.getMiningPath();
        assertEquals(1, snapshot.size());

        data.addPathLocation(loc(2));

        assertEquals(1, snapshot.size(), "o snapshot não pode mudar depois de entregue");
        assertEquals(2, data.getMiningPath().size());
    }

    @Test
    @DisplayName("snapshot do caminho é imutável")
    void snapshotImutavel() {
        PlayerData data = newData();
        data.addPathLocation(loc(1));
        List<Location> snapshot = data.getMiningPath();
        org.junit.jupiter.api.Assertions.assertThrows(
                UnsupportedOperationException.class, () -> snapshot.add(loc(9)));
    }

    @Test
    @DisplayName("path é limitado a 500 entradas")
    void pathLimitado() {
        PlayerData data = newData();
        for (int i = 0; i < 900; i++) data.addPathLocation(loc(i));
        assertEquals(500, data.getMiningPath().size());
    }

    @Test
    @DisplayName("getDetectorScores devolve cópia nova a cada chamada")
    void detectorScoresCopia() {
        PlayerData.RiskProfile profile = new PlayerData.RiskProfile(
                UUID.nameUUIDFromBytes("risk".getBytes()));

        var a = profile.getDetectorScores();
        var b = profile.getDetectorScores();

        assertNotNull(a);
        assertNotNull(b);
        assertTrue(a != b, "cada chamada deve devolver uma cópia nova");
        org.junit.jupiter.api.Assertions.assertThrows(
                UnsupportedOperationException.class, () -> a.put("x", 1.0));
    }

    private static void await(CountDownLatch latch) {
        try { latch.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}