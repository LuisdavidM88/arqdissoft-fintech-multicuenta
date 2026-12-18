package ec.udla.fintech.alertas.aplicacion;

import ec.udla.fintech.alertas.dominio.Senal;
import ec.udla.fintech.alertas.dominio.TipoRegla;
import ec.udla.fintech.alertas.eventos.MovimientoInusual;
import ec.udla.fintech.alertas.persistencia.Regla;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Reglas de decisión sin base de datos ni broker. */
class EvaluadorReglasTest {

    private final EvaluadorReglas evaluador = new EvaluadorReglas();
    private static final UUID TITULAR = UUID.randomUUID();
    /** 02:17 en Ecuador */
    private static final Instant MADRUGADA = Instant.parse("2026-12-14T07:17:00Z");
    /** 15:30 en Ecuador */
    private static final Instant TARDE = Instant.parse("2026-12-14T20:30:00Z");

    private static MovimientoInusual movimiento(Instant fecha, String monto, String comercio, Senal... senales) {
        return new MovimientoInusual(UUID.randomUUID(), "MovimientoInusual", 1, Instant.now(), UUID.randomUUID(), TITULAR,
                UUID.randomUUID(), "BANCO_A", UUID.randomUUID(), fecha, new BigDecimal(monto), "USD", "COMPRA", comercio,
                List.of(senales), 7, new BigDecimal("28.16"), new BigDecimal("65.69"));
    }

    private static Regla regla(TipoRegla tipo, String monto, String desde, String hasta, String... canales) {
        Regla r = Regla.nueva(TITULAR, Instant.now());
        r.configurar(tipo, monto == null ? null : new BigDecimal(monto), desde == null ? null : LocalTime.parse(desde),
                hasta == null ? null : LocalTime.parse(hasta), List.of(canales), true);
        return r;
    }

    @Test
    void elMontoAtipicoSiempreGeneraAlertaPorTodosLosCanales() {
        Optional<Decision> d = evaluador.evaluar(movimiento(TARDE, "1850.00", "Tecno Import", Senal.MONTO_ATIPICO),
                List.of(), false);

        assertThat(d).isPresent();
        assertThat(d.get().motivo()).isEqualTo("El monto supera 65 veces tu promedio de 30 días (28,16 USD)");
        assertThat(d.get().canales()).containsExactly("push", "correo");
        assertThat(d.get().reglaId()).isNull();
    }

    @Test
    void sinReglasLasOtrasSenalesTambienAlertan() {
        Optional<Decision> d = evaluador.evaluar(movimiento(MADRUGADA, "1850.00", "Tecno Import",
                Senal.HORARIO_NOCTURNO, Senal.MONTO_ELEVADO), List.of(), false);

        assertThat(d.get().motivos()).containsExactly("Movimiento en horario nocturno (02:17)",
                "Monto elevado: 1.850,00 USD");
    }

    @Test
    void conReglasSoloAlertaLoQueElUsuarioPidio() {
        Regla limite = regla(TipoRegla.MONTO_MAXIMO, "2000", null, null, "push");

        assertThat(evaluador.evaluar(movimiento(MADRUGADA, "1850.00", "Tecno Import", Senal.HORARIO_NOCTURNO),
                List.of(limite), false)).isEmpty();
        Optional<Decision> d = evaluador.evaluar(movimiento(TARDE, "2500.00", "Tecno Import", Senal.MONTO_ELEVADO),
                List.of(limite), false);
        assertThat(d.get().motivo()).isEqualTo("El monto supera tu límite de 2.000,00 USD");
        assertThat(d.get().canales()).containsExactly("push");
        assertThat(d.get().reglaId()).isEqualTo(limite.getId());
    }

    @Test
    void laFranjaHorariaPuedeCruzarLaMedianoche() {
        Regla noche = regla(TipoRegla.HORARIO, null, "23:00", "06:00", "correo");

        Optional<Decision> d = evaluador.evaluar(movimiento(MADRUGADA, "40.00", "Farmacia", Senal.HORARIO_NOCTURNO),
                List.of(noche), false);

        assertThat(d.get().motivo()).isEqualTo("Movimiento a las 02:17, dentro de tu horario de alerta (23:00–06:00)");
        assertThat(EvaluadorReglas.enFranja(LocalTime.of(23, 30), LocalTime.of(23, 0), LocalTime.of(6, 0))).isTrue();
        assertThat(EvaluadorReglas.enFranja(LocalTime.of(6, 0), LocalTime.of(23, 0), LocalTime.of(6, 0))).isFalse();
        assertThat(EvaluadorReglas.enFranja(LocalTime.of(10, 0), LocalTime.of(9, 0), LocalTime.of(17, 0))).isTrue();
    }

    @Test
    void unComercioReconocidoNoDisparaLaReglaDeComercioNuevo() {
        Regla nuevo = regla(TipoRegla.COMERCIO_NUEVO, null, null, null, "push", "correo");
        MovimientoInusual m = movimiento(TARDE, "1200.00", "Tecno Import", Senal.MONTO_ELEVADO);

        assertThat(evaluador.evaluar(m, List.of(nuevo), false).get().motivo())
                .isEqualTo("Comercio que no has reconocido: Tecno Import");
        assertThat(evaluador.evaluar(m, List.of(nuevo), true)).isEmpty();
    }

    @Test
    void variasReglasSumanMotivosYCanales() {
        Regla limite = regla(TipoRegla.MONTO_MAXIMO, "500", null, null, "push");
        Regla noche = regla(TipoRegla.HORARIO, null, "00:00", "05:00", "correo");

        Decision d = evaluador.evaluar(movimiento(MADRUGADA, "1850.00", "Tecno Import", Senal.MONTO_ATIPICO,
                Senal.HORARIO_NOCTURNO), List.of(limite, noche), false).orElseThrow();

        assertThat(d.motivos()).hasSize(3);
        assertThat(d.canales()).containsExactly("push", "correo");
        assertThat(d.reglaId()).isEqualTo(limite.getId());
    }
}
