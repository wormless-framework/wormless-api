package com.wormless.dto.response;

import com.wormless.entities.enums.Severidade;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AnaliseJobResponseDTO {

    private Long analiseId;

    private String status;

    private boolean ameacaDetectada;

    private Severidade severidade;

    /** {@code APROVADO}, {@code REVISAR} ou {@code BLOQUEADO}. */
    private String veredito;

    private String justificativaVeredito;

    private String resumo;

    private List<String> testes;

    private List<AchadoDTO> achados;

    private RelatorioIADTO relatorioIA;
}