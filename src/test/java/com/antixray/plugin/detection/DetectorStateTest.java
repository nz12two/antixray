package com.antixray.plugin.detection;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Trava o contrato de decaimento do DetectorState.
 *
 * Regressão que motivou o teste: sem decaimento, a suspeita só somava dentro da
 * janela de 30s e ficava travada no teto de 100 até o reset — um detector que
 * dispara três vezes marcava o jogador como 100 e não mais descia.
 */
class DetectorStateTest {

    private static final long T0 = 1_000_000L;
    private static final UUID PLAYER = UUID.nameUUIDFromBytes("teste".getBytes());

    @Test
    @DisplayName("suspeita acumulada não satura o teto com poucos triggers dentro da janela")
    void naoSaturaComPoucosTriggers() {
        DetectorState state = new DetectorState(PLAYER, "ClusterDetector");

        state.recordTrigger(50, T0);
        state.recordTrigger(50, T0 + 1_000);

        assertTrue(state.getAccumulatedSuspicion() < 100,
                "poucos triggers não podem saturar o teto de 100");
    }

    @Test
    @DisplayName("suspeita decai com o tempo entre triggers, em vez de só subir")
    void decaiEntreTriggers() {
        DetectorState state = new DetectorState(PLAYER, "TunnelDetector");

        state.recordTrigger(40, T0);
        double aposPrimeiro = state.getAccumulatedSuspicion();

        // 15s sem trigger = metade da janela: deve perder parte da suspeita.
        state.recordTrigger(0, T0 + 15_000);

        assertTrue(state.getAccumulatedSuspicion() < aposPrimeiro,
                "sem trigger por meia janela a suspeita tem que cair, não ficar igual");
    }

    @Test
    @DisplayName("gap maior que a janela zera a suspeita")
    void gapLongoZera() {
        DetectorState state = new DetectorState(PLAYER, "LuckDetector");

        state.recordTrigger(80, T0);
        state.recordTrigger(5, T0 + DetectorState.WINDOW_MS + 1);

        assertEquals(5.0, state.getAccumulatedSuspicion(), 0.001,
                "passou da janela, o acumulador anterior não pode sobreviver");
    }

    @Test
    @DisplayName("janela de 30s sem trigger deixa o detector inativo")
    void inativoAposJanela() {
        DetectorState state = new DetectorState(PLAYER, "RareOreDetector");
        state.recordTrigger(60, T0);

        assertTrue(state.isActive(T0 + 1_000));
        assertFalse(state.isActive(T0 + DetectorState.WINDOW_MS));
    }

    @Test
    @DisplayName("reset limpa score, contadores e pico")
    void resetLimpaTudo() {
        DetectorState state = new DetectorState(PLAYER, "ClusterDetector");
        state.recordTrigger(90, T0);
        state.recordTrigger(90, T0 + 100);

        state.reset();

        assertEquals(0.0, state.getAccumulatedSuspicion(), 0.001);
        assertEquals(0, state.getTriggerCount());
        assertEquals(0, state.getWindowCount());
        assertEquals(0.0, state.getPeakScore(), 0.001);
    }

    @Test
    @DisplayName("peakScore guarda o maior score da janela")
    void peakGuardaMaior() {
        DetectorState state = new DetectorState(PLAYER, "WallTrackingDetector");
        state.recordTrigger(30, T0);
        state.recordTrigger(75, T0 + 500);
        state.recordTrigger(20, T0 + 1_000);

        assertEquals(75.0, state.getPeakScore(), 0.001);
        assertEquals(3, state.getTriggerCount());
    }
}