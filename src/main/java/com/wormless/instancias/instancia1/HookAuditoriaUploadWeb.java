package com.wormless.instancias.instancia1;

import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Instância web — hook de auditoria.
 *
 * <p>Na versão web qualquer pessoa pode enviar arquivos, então é útil ter uma
 * trilha de auditoria: qual teste rodou sobre qual upload (identificado pelo
 * SHA-256, nunca pelo conteúdo).</p>
 *
 * <p>Hook estendido: <b>{@code antesDoTeste}</b>. Os demais ficam com a
 * implementação padrão da interface (neutra).</p>
 */
@Component
// só entra na esteira quando a instância web está ativa
@ConditionalOnProperty(name = "wormless.instancia", havingValue = "web")
public class HookAuditoriaUploadWeb implements HookTesteSeguranca {

    private static final Logger LOG = LoggerFactory.getLogger(HookAuditoriaUploadWeb.class);

    /** Roda primeiro na cadeia: a auditoria deve acontecer antes de qualquer outro hook. */
    @Override
    public int ordem() {
        return 10;
    }

    /**
     * Chamado pelo template imediatamente antes de cada teste.
     * Apenas observa — não altera o contexto nem o teste.
     */
    @Override
    public void antesDoTeste(TesteSeguranca teste, ContextoAnalise contexto) {
        LOG.info(
                "[WEB] Executando teste '{}' sobre o upload '{}' (sha256={}, {} bytes).",
                teste.id(),
                contexto.nomeArquivo(),
                contexto.sha256(),
                contexto.tamanho()
        );
    }
}
