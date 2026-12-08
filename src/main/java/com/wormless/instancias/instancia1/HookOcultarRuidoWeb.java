package com.wormless.instancias.instancia1;

import com.wormless.analise.Achado;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import com.wormless.entities.enums.Severidade;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Instância web — hook que filtra ruído.
 *
 * <p>Achados de severidade {@code BAIXA} são observações de contexto (ex.: um
 * teste que não conseguiu terminar). Para um analista eles são úteis, mas para
 * o usuário leigo da versão web só geram dúvida. Esta instância os remove do
 * relatório exibido no site.</p>
 *
 * <p>Relação com o hook 2 (veredito): uploads manuais são decididos pelo
 * {@code VereditoSOC}, que já aprova arquivos só com achados {@code BAIXA}.
 * Por isso este filtro não muda a decisão, só deixa o relatório mais
 * limpo.</p>
 *
 * <p>Hook estendido: <b>{@code aposTeste}</b>, usado aqui como <i>filtro</i>.</p>
 */
@Component
@ConditionalOnProperty(name = "wormless.instancia", havingValue = "web")
public class HookOcultarRuidoWeb implements HookTesteSeguranca {

    /** Filtra antes da orientação (ordem 200), para não orientar achados que serão descartados. */
    @Override
    public int ordem() {
        return 100;
    }

    /**
     * Recebe os achados do teste (ou do hook anterior) e devolve apenas os de
     * severidade média ou superior.
     */
    @Override
    public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
        return achados.stream()
                .filter(achado -> achado.severidade().ordinal() >= Severidade.MEDIA.ordinal())
                .toList();
    }
}
