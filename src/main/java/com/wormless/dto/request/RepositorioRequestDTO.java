package com.wormless.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RepositorioRequestDTO {
    
    @NotBlank(message = "A URL do repositório deve ser informada.")
    private String url;

    private String caminhoArquivo;

    /**
     * Branch ou ref a analisar, ex.: {@code feature/x} ou
     * {@code refs/pull/12/head}. Vazia: branch padrão do repositório.
     */
    private String referencia;
}