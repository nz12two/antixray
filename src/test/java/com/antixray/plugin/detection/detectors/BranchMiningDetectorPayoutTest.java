package com.antixray.plugin.detection.detectors;

import com.antixray.plugin.detection.result.DetectionResult;
import com.antixray.plugin.model.PlayerData;
import org.bukkit.Location;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Trava o portao de payout do BranchMiningDetector: ramo que nao paga nao e x-ray.
 *
 * Medido 2026-10-13 no harness, sem reset, 6 rodadas acumuladas de cada conduta:
 *
 *                  antes          depois
 *   xray            71 cravado ->  73 cravado
 *   honesto         68 achata  ->  66 achata
 *   separacao       3 pontos   ->  7 pontos
 *
 * Sem este portao nao ha como acumular: o TemporalRiskEngine faz media ponderada
 * e nunca passa do lote atual, entao com 3 pontos de distancia o trapaceiro e o
 * honesto sobem juntos.
 *
 * Este detector so media GEOMETRIA, e a geometria e a mesma dos dois lados — o
 * roteiro honesto tem as intencoes de abrir galeria lateral curta e de subir
 * quando o veio nao pagou, que sao strip mining de verdade. Por isso o teste
 * usa o MESMO caminho para as duas situacoes: o que muda e o payout, e o
 * caminho nao pode ser a variavel que decide.
 */
class BranchMiningDetectorPayoutTest {

    private static final UUID PLAYER = UUID.nameUUIDFromBytes("branch-payout".getBytes());

    /** Zigue-zague de 90 graus: todo passo vira, entao a razao de ramos e ~1,0. */
    private PlayerData zigueZague(int blocos, int ores) {
        PlayerData data = new PlayerData(PLAYER, "teste");
        double x = 100, z = 100;
        boolean eixoX = true;
        for (int i = 0; i < 120; i++) {
            data.addPathLocation(new Location(null, x, 20, z));
            if (eixoX) {
                x += 1;
                if (i % 3 == 2) eixoX = false;
            } else {
                z += 1;
                if (i % 3 == 2) eixoX = true;
            }
        }
        data.setTotalBlocksMined(blocos);
        data.setTotalOresFound(ores);
        return data;
    }

    @Test
    @DisplayName("ramo com payout: dispara mesmo com a mesma geometria")
    void ramoQuePagaDispara() {
        DetectionResult r = new BranchMiningDetector().analyze(zigueZague(120, 25));
        assertNotNull(r, "ramo que pagou 25 minerios nao foi detectado");
    }

    @Test
    @DisplayName("ramo sem payout: nao e evidencia de x-ray")
    void ramoQueNaoPagaNaoDispara() {
        assertNull(new BranchMiningDetector().analyze(zigueZague(120, 0)),
                "strip mining com 120 blocos e ZERO minerio foi acusado de x-ray");
    }

    @Test
    @DisplayName("poucos blocos: sem amostra suficiente, o portao nao se aplica")
    void poucosBlocosNaoTemPorteao() {
        // Com 10 blocos quebrados o plugin nao tem historico nenhum para dizer
        // que o ramo nao pagou: absence de minério aqui e so falta de dados,
        // e continua sendo evidencia de geometria.
        assertNotNull(new BranchMiningDetector().analyze(zigueZague(10, 0)));
    }
}