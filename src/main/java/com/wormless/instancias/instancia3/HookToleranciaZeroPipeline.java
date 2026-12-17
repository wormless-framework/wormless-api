package com.wormless.instancias.instancia3;

import com.wormless.analise.Achado;
import com.wormless.analise.CategoriaTeste;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import com.wormless.entities.enums.Severidade;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Instância pipeline — hook que endurece a política de severidade.
 *
 * <p>Um artefato que vai para produção não pode ter estrutura adulterada
 * (polyglot, executável estranho) nem apontar para servidores suspeitos. Por
 * isso, na pipeline, achados das categorias {@code ESTRUTURAL} e {@code REDE}
 * sobem um nível de severidade.</p>
 *
 * <p>Relação com o hook 2 (veredito): análises de pipeline são decididas pelo
 * {@code VereditoCI}, que bloqueia a partir de um limiar (padrão {@code ALTA},
 * propriedade {@code wormless.veredito.ci.limiar}). Assim, um achado
 * estrutural {@code MEDIA}, que antes passaria, vira {@code ALTA} aqui e o
 * job é rejeitado, barrando o merge/deploy. O hook 1 muda os achados; o
 * hook 2 continua decidindo sozinho o que fazer com eles.</p>
 *
 * <p>Hook estendido: <b>{@code aposTeste}</b>, usado aqui para
 * <i>reclassificar</i> os achados. A regra de detecção de cada teste continua
 * intacta; só a consequência muda nesta instância.</p>
 */
@Component
public class HookToleranciaZeroPipeline implements HookTesteSeguranca {

    /** Categorias tratadas com tolerância zero em artefatos de build. */
    private static final Set<CategoriaTeste> CATEGORIAS_CRITICAS = Set.of(
            CategoriaTeste.ESTRUTURAL,
            CategoriaTeste.REDE
    );

    /**
     * Antes do filtro de ruído da instância web (ordem 100): com as duas ligadas,
     * o achado é elevado primeiro e só depois filtrado, sempre na mesma ordem.
     */
    @Override
    public int ordem() {
        return 90;
    }

    @Override
    public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {

        // Política de tolerância zero só vale para artefatos de pipeline.
        if (!contexto.vemDePipeline()) {
            return achados;
        }

        return achados.stream()
                .map(this::escalar)
                .toList();
    }

    /** Sobe um nível de severidade (sem passar de CRITICA) se a categoria for crítica. */
    private Achado escalar(Achado achado) {

        if (!CATEGORIAS_CRITICAS.contains(achado.categoria())
                || achado.severidade() == Severidade.CRITICA) {
            return achado;
        }

        Severidade novaSeveridade = Severidade.values()[achado.severidade().ordinal() + 1];

        // Achado é imutável: cria um novo com a severidade ajustada e deixa o motivo registrado.
        return new Achado(
                achado.idTeste(),
                achado.categoria(),
                novaSeveridade,
                achado.tecnica(),
                achado.descricao() + " [Pipeline: severidade elevada por política de tolerância zero.]",
                achado.evidencia()
        );
    }
}
