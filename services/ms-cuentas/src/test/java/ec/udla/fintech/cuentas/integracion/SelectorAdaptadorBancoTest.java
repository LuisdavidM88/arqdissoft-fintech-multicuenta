package ec.udla.fintech.cuentas.integracion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.soporte.AdaptadorFalso;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SelectorAdaptadorBancoTest {

    @Test
    void entregaLaEstrategiaQueCorrespondeACadaBanco() {
        AdaptadorFalso a = new AdaptadorFalso(BancoId.BANCO_A);
        AdaptadorFalso b = new AdaptadorFalso(BancoId.BANCO_B);
        AdaptadorFalso c = new AdaptadorFalso(BancoId.BANCO_C);
        SelectorAdaptadorBanco selector = new SelectorAdaptadorBanco(List.of(c, a, b));

        assertThat(selector.para(BancoId.BANCO_A)).isSameAs(a);
        assertThat(selector.para(BancoId.BANCO_B)).isSameAs(b);
        assertThat(selector.para(BancoId.BANCO_C)).isSameAs(c);
        assertThat(selector.bancosSoportados()).containsExactly(BancoId.BANCO_A, BancoId.BANCO_B, BancoId.BANCO_C);
    }

    @Test
    void fallaSiNoHayAdaptadorParaElBanco() {
        SelectorAdaptadorBanco selector = new SelectorAdaptadorBanco(List.of(new AdaptadorFalso(BancoId.BANCO_A)));

        assertThatThrownBy(() -> selector.para(BancoId.BANCO_C))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BANCO_C");
    }

    @Test
    void noPermiteDosAdaptadoresParaElMismoBanco() {
        assertThatThrownBy(() -> new SelectorAdaptadorBanco(List.of(
                new AdaptadorFalso(BancoId.BANCO_B), new AdaptadorFalso(BancoId.BANCO_B))))
                .isInstanceOf(IllegalStateException.class);
    }
}
