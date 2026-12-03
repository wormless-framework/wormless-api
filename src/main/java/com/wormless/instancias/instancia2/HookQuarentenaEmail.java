package com.wormless.instancias.instancia2;

import com.wormless.analise.Achado;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import com.wormless.entities.enums.Severidade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Instância e-mail — hook que sinaliza anexos para quarentena.
 *
 * <p>É o último hook da cadeia, então enxerga os achados já reclassificados
 * pelos hooks anteriores. Se houver algum achado {@code CRITICA}, registra em
 * log que o anexo deve ser retido em quarentena — o gateway de e-mail consome
 * esse aviso.</p>
 *
 * <p>Relação com o hook 2 (veredito): como os achados de rede já chegam
 * como {@code CRITICA}, o {@code VereditoSOC} encaminha o anexo para
 * {@code REVISAR}. A quarentena segura o anexo enquanto o analista não
 * decide.</p>
 *
 * <p>Hook estendido: <b>{@code aposTeste}</b>, usado como <i>observador</i>:
 * dispara uma ação mas não altera os achados.</p>
 */
@Component
@ConditionalOnProperty(name = "wormless.instancia", havingValue = "email")
public class HookQuarentenaEmail implements HookTesteSeguranca {

    private static final Logger LOG = LoggerFactory.getLogger(HookQuarentenaEmail.class);

    /** Último da cadeia: precisa ver o resultado final de todos os outros hooks. */
    @Override
    public int ordem() {
        return 1000;
    }

    @Override
    public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {

        boolean critico = achados.stream()
                .anyMatch(achado -> achado.severidade() == Severidade.CRITICA);

        if (critico) {
            LOG.warn(
                    "[E-MAIL] Anexo '{}' (sha256={}) marcado para QUARENTENA pelo teste '{}'.",
                    contexto.nomeArquivo(),
                    contexto.sha256(),
                    teste.id()
            );
        }

        // Observador: não altera nada.
        return achados;
    }
}
