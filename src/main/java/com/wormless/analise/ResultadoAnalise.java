package com.wormless.analise;

import com.wormless.analise.politica.PoliticaSeveridade;
import com.wormless.entities.enums.Severidade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Agregado dos achados de uma análise, com as consultas derivadas usadas pela
 * API e pela geração de relatório.
 *
 * @param achados detecções produzidas pelos testes, na ordem de execução
 */
public record ResultadoAnalise(List<Achado> achados) {

    public ResultadoAnalise {
        achados = List.copyOf(achados);
    }

    public static ResultadoAnalise vazio() {
        return new ResultadoAnalise(List.of());
    }

    /** Calcula a severidade geral aplicando a política de severidade ativa. */
    public Severidade severidadeGeral(PoliticaSeveridade politica) {
        Objects.requireNonNull(politica, "politica");
        return politica.calcular(achados);
    }

    /** Descrições legíveis, no formato exposto pela API. */
    public List<String> descricoes() {
        return achados.stream().map(Achado::paraTexto).toList();
    }

    /** Identificadores MITRE ATT&CK distintos, preservando a ordem de detecção. */
    public List<String> tecnicasMitre() {
        return achados.stream()
                .map(Achado::tecnica)
                .filter(tecnica -> tecnica != null)
                .map(tecnica -> tecnica.getId())
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream()
                .toList();
    }

    /**
     * Serializa os achados para {@code AnaliseJob.resultadoBruto}: uma linha
     * por detecção, texto vazio quando nada foi encontrado.
     */
    public String paraResultadoBruto() {
        return achados.stream()
                .map(Achado::paraLinha)
                .collect(Collectors.joining("\n"));
    }

    /** Reconstrói o resultado a partir do conteúdo persistido. */
    public static ResultadoAnalise deResultadoBruto(String bruto) {

        if (bruto == null || bruto.isBlank()) {
            return vazio();
        }

        List<Achado> recuperados = new ArrayList<>();

        for (String linha : Arrays.asList(bruto.split("\n"))) {
            if (!linha.isBlank()) {
                recuperados.add(Achado.deLinha(linha));
            }
        }

        return new ResultadoAnalise(recuperados);
    }
}
