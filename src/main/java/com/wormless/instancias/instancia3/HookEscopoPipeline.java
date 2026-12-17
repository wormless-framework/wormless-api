package com.wormless.instancias.instancia3;

import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * Instância pipeline — hook de guarda que define o escopo dos testes.
 *
 * <p>Artefatos de build têm características próprias que confundem alguns
 * testes do framework:</p>
 *
 * <ul>
 *   <li>Todo {@code .zip}/{@code .jar} é comprimido, então o teste de
 *       {@code ENTROPIA} sempre acusaria "conteúdo empacotado/cifrado" —
 *       falso positivo garantido;</li>
 *   <li>Os testes de documentos ({@code PDF_MARCADORES},
 *       {@code DOC_OFFICE}) não fazem sentido para saída de compilação.</li>
 * </ul>
 *
 * <p>Hook estendido: <b>{@code deveExecutar}</b>. Retornar {@code false} faz o
 * template pular o teste — sem editar o teste e sem editar o template.</p>
 */
@Component
public class HookEscopoPipeline implements HookTesteSeguranca {

    private static final Logger LOG = LoggerFactory.getLogger(HookEscopoPipeline.class);

    /** Testes de documento que nunca rodam sobre artefatos de build. */
    private static final Set<String> TESTES_FORA_DO_ESCOPO = Set.of("PDF_MARCADORES", "DOC_OFFICE");

    /** Extensões de artefato compactado, onde alta entropia é o normal. */
    private static final Set<String> EXTENSOES_COMPACTADAS = Set.of(".zip", ".jar", ".war", ".gz");

    /** Guarda roda cedo: não adianta outros hooks prepararem um teste que será pulado. */
    @Override
    public int ordem() {
        return 10;
    }

    @Override
    public boolean deveExecutar(TesteSeguranca teste, ContextoAnalise contexto) {

        // Só restringe o escopo de jobs vindos de pipeline; upload manual roda tudo.
        if (!contexto.vemDePipeline()) {
            return true;
        }

        if (TESTES_FORA_DO_ESCOPO.contains(teste.id())) {
            LOG.debug("[PIPELINE] Teste '{}' fora do escopo de artefatos de build.", teste.id());
            return false;
        }

        if ("ENTROPIA".equals(teste.id()) && artefatoCompactado(contexto)) {
            LOG.debug("[PIPELINE] Entropia ignorada para artefato compactado '{}'.", contexto.nomeArquivo());
            return false;
        }

        // Qualquer outro teste segue normalmente.
        return true;
    }

    private static boolean artefatoCompactado(ContextoAnalise contexto) {

        if (contexto.nomeArquivo() == null) {
            return false;
        }

        String nome = contexto.nomeArquivo().toLowerCase(Locale.ROOT);
        return EXTENSOES_COMPACTADAS.stream().anyMatch(nome::endsWith);
    }
}
