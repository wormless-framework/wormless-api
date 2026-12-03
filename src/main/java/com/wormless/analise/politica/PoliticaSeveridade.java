package com.wormless.analise.politica;

import com.wormless.analise.Achado;
import com.wormless.entities.enums.Severidade;

import java.util.List;


/**
 * Estratégia para consolidar a severidade geral 
 * a partir da lista de achados retornada pelos testes
 *  
*/
public interface PoliticaSeveridade {

    Severidade calcular(List<Achado> achados);
    
    // Por padrão, considera-se ameaça a partir de severidade MEDIA.
    // Sobscrever esse critério para políticas mais rrestritivas
    default boolean ameacaDetectada(List<Achado> achados) {
        return calcular(achados).ordinal() >= Severidade.MEDIA.ordinal();
    }

}