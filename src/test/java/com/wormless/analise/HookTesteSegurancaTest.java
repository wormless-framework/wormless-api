package com.wormless.analise;

import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.entities.enums.Severidade;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HookTesteSegurancaTest {

    private static final ContextoAnalise CONTEXTO =
            ContextoAnalise.de("a.pdf", null, "conteudo".getBytes(StandardCharsets.ISO_8859_1));

    /** Teste fixo que sempre devolve um achado MEDIA. */
    private static TesteSegurancaTemplate teste(String id) {
        return new TesteSegurancaTemplate() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public String nome() {
                return id;
            }

            @Override
            public CategoriaTeste categoria() {
                return CategoriaTeste.ESTATICA;
            }

            @Override
            protected List<Achado> detectar(ContextoAnalise contexto) {
                return List.of(achado(Severidade.MEDIA, null, "achado de " + id, ""));
            }
        };
    }

    /** Registra os hooks no template de cada teste (como o Spring faz) e roda o motor inalterado. */
    private static List<Achado> analisar(List<TesteSegurancaTemplate> testes, HookTesteSeguranca... hooks) {
        testes.forEach(teste -> teste.registrarHooks(List.of(hooks)));
        return new MotorAnaliseSeguranca(List.<TesteSeguranca>copyOf(testes)).analisar(CONTEXTO).achados();
    }

    @Nested
    class SemHooks {

        @Test
        void motorSeComportaComoAntes() {
            assertThat(new MotorAnaliseSeguranca(List.of(teste("A"))).analisar(CONTEXTO).achados())
                    .extracting(Achado::idTeste)
                    .containsExactly("A");
        }
    }

    @Nested
    class DeveExecutar {

        @Test
        void falsePulaOTeste() {
            HookTesteSeguranca pularA = new HookTesteSeguranca() {
                @Override
                public boolean deveExecutar(TesteSeguranca teste, ContextoAnalise contexto) {
                    return !"A".equals(teste.id());
                }
            };

            assertThat(analisar(List.of(teste("A"), teste("B")), pularA))
                    .extracting(Achado::idTeste)
                    .containsExactly("B");
        }
    }

    @Nested
    class Ordem {

        @Test
        void hooksExecutamPelaOrdemEAntesEDepoisDoTeste() {
            List<String> chamadas = new ArrayList<>();

            HookTesteSeguranca segundo = hookRegistrador("segundo", 20, chamadas);
            HookTesteSeguranca primeiro = hookRegistrador("primeiro", 10, chamadas);

            analisar(List.of(teste("A")), segundo, primeiro);

            assertThat(chamadas).containsExactly(
                    "primeiro.antes", "segundo.antes", "primeiro.apos", "segundo.apos");
        }

        private HookTesteSeguranca hookRegistrador(String nome, int ordem, List<String> chamadas) {
            return new HookTesteSeguranca() {
                @Override
                public int ordem() {
                    return ordem;
                }

                @Override
                public void antesDoTeste(TesteSeguranca teste, ContextoAnalise contexto) {
                    chamadas.add(nome + ".antes");
                }

                @Override
                public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
                    chamadas.add(nome + ".apos");
                    return achados;
                }
            };
        }
    }

    @Nested
    class AposTeste {

        @Test
        void podeAcrescentarAchados() {
            HookTesteSeguranca acrescenta = new HookTesteSeguranca() {
                @Override
                public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
                    List<Achado> novos = new ArrayList<>(achados);
                    novos.add(new Achado("EXTRA", CategoriaTeste.REDE, Severidade.ALTA, null, "extra", ""));
                    return novos;
                }
            };

            assertThat(analisar(List.of(teste("A")), acrescenta))
                    .extracting(Achado::idTeste)
                    .containsExactly("A", "EXTRA");
        }

        @Test
        void retornoNuloEquivaleANenhumAchado() {
            HookTesteSeguranca nulo = new HookTesteSeguranca() {
                @Override
                public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
                    return null;
                }
            };

            assertThat(analisar(List.of(teste("A")), nulo)).isEmpty();
        }
    }

    @Nested
    class Isolamento {

        @Test
        void hookComDefeitoNaoDerrubaAAnalise() {
            HookTesteSeguranca quebrado = new HookTesteSeguranca() {
                @Override
                public boolean deveExecutar(TesteSeguranca teste, ContextoAnalise contexto) {
                    throw new IllegalStateException("defeito");
                }

                @Override
                public void antesDoTeste(TesteSeguranca teste, ContextoAnalise contexto) {
                    throw new IllegalStateException("defeito");
                }

                @Override
                public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
                    throw new IllegalStateException("defeito");
                }
            };

            assertThat(analisar(List.of(teste("A")), quebrado))
                    .extracting(Achado::idTeste)
                    .containsExactly("A");
        }
    }
}
