package com.antixray.plugin.config;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * O config.yml que viaja dentro do jar tem que ser YAML VALIDO e ter a secao
 * `detectors:` — se nao tiver, o Bukkit loga uma InvalidConfigurationException e
 * entrega um config VAZIO, e o plugin inteiro passa a rodar nos padroes embutidos.
 *
 * Medido 2026-10-12 no harness: tres linhas da lista `paranoia.materials` estavam
 * com indentacao errada. O arquivo nao fazia parse, o plugin rodava com weight 10
 * / threshold 50 / cooldown 30 para TODO detector, e calibracao nenhuma produzia
 * efeito — mexer no cooldown movia o erro de lugar porque o arquivo nunca era lido.
 * O sintoma (config parece ignorar tudo) e indistinguivel de "os valores estao
 * errados", entao nada acusava o arquivo. Este teste e o que acusa.
 */
class ConfigYamlValidityTest {

    @Test
    void configDoJarFazParseETemSecaoDetectors() throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("config.yml")) {
            assertNotNull(in, "config.yml nao esta no jar");

            Object raiz;
            try {
                raiz = new Yaml().load(in);
            } catch (Exception e) {
                fail("config.yml nao faz parse — o Bukkit vai descartar o arquivo e o "
                        + "plugin roda so nos padroes: " + e.getMessage());
                return;
            }

            assertTrue(raiz instanceof Map, "a raiz do config.yml deveria ser um mapeamento");

            @SuppressWarnings("unchecked")
            Map<String, Object> mapa = (Map<String, Object>) raiz;
            assertFalse(mapa.isEmpty(), "config.yml parseou mas veio vazio — "
                    + "o Bukkit caira no DEFAULT e todo detector usara o mesmo peso");

            Object detectors = mapa.get("detectors");
            assertTrue(detectors instanceof Map, "falta a secao `detectors:` no config.yml");
            assertFalse(((Map<?, ?>) detectors).isEmpty(),
                    "`detectors:` esta vazia: todo detector caira no DEFAULT");

            @SuppressWarnings("unchecked")
            Map<String, Object> mapaDetectores = (Map<String, Object>) detectors;

            List<String> semPeso = new ArrayList<>();
            for (Map.Entry<String, Object> e : mapaDetectores.entrySet()) {
                if (e.getValue() instanceof Map<?, ?> sec && !((Map<?, ?>) e.getValue()).containsKey("weight")) {
                    semPeso.add(e.getKey());
                }
            }
            assertTrue(semPeso.isEmpty(),
                    "detectores sem `weight:` — usam o padrao 10 em silencio: " + semPeso);
        }
    }
}