package com.wormless.instancias.instancia2;

import com.wormless.analise.Achado;
import com.wormless.analise.CategoriaTeste;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import com.wormless.analise.mitre.TecnicaMitre;
import com.wormless.entities.enums.Severidade;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Instância e-mail — hook que acrescenta um achado de política.
 *
 * <p>Num site de upload, um {@code .exe} pode ser legítimo. Num e-mail, não:
 * executável anexado é bloqueado por política, mesmo que o teste estrutural
 * não encontre nada de errado nele. Este hook <b>acrescenta</b> um achado
 * novo, com a técnica MITRE "User Execution: Malicious File".</p>
 *
 * <p>Hook estendido: <b>{@code aposTeste}</b>, usado para <i>adicionar</i>
 * achados. Ele age só depois do teste {@code PE_EXECUTAVEL}, para que o
 * achado de política apareça uma única vez por anexo.</p>
 */
@Component
@ConditionalOnProperty(name = "wormless.instancia", havingValue = "email")
public class HookAnexoExecutavelEmail implements HookTesteSeguranca {

    /** Identificador próprio da instância, para diferenciar do achado do framework. */
    private static final String ID_POLITICA = "EMAIL_POLITICA_EXE";

    /** Assinatura de executável Windows (os dois primeiros bytes "MZ"). */
    private static final String ASSINATURA_PE = "MZ";

    @Override
    public int ordem() {
        return 60;
    }

    @Override
    public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {

        // Só atua uma vez, logo após o teste de executáveis do framework.
        if (!"PE_EXECUTAVEL".equals(teste.id()) || !anexoExecutavel(contexto)) {
            return achados;
        }

        // A lista recebida é imutável: copia antes de acrescentar.
        List<Achado> comPolitica = new ArrayList<>(achados);
        comPolitica.add(new Achado(
                ID_POLITICA,
                CategoriaTeste.ESTRUTURAL,
                Severidade.ALTA,
                TecnicaMitre.T1204_002,
                "Executável anexado em e-mail: por política, programas não são entregues por e-mail, "
                        + "pois esta é a forma mais comum de levar o usuário a executar malware.",
                contexto.nomeArquivo()
        ));

        return comPolitica;
    }

    /** Considera o conteúdo real (magic bytes), não só a extensão, que o remetente controla. */
    private static boolean anexoExecutavel(ContextoAnalise contexto) {
        return contexto.conteudo() != null && contexto.conteudo().startsWith(ASSINATURA_PE);
    }
}
