package ec.udla.fintech.detector;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La lógica de la función sin RabbitMQ ni Spring. */
class DetectorTest {

    private final Detector detector = new Detector(new PropiedadesDetector(new BigDecimal("3.0"), 3,
            new BigDecimal("1000.00"), LocalTime.MIDNIGHT, LocalTime.of(5, 0)),
            Clock.fixed(Instant.parse("2026-12-17T12:00:00Z"), ZoneOffset.UTC));

    static MovimientoNuevo movimiento(UUID idEvento, String tipo, String monto, String fecha, int debitos, String promedio) {
        return new MovimientoNuevo(idEvento, "MovimientoNuevo", 1, Instant.now(), UUID.randomUUID(), UUID.randomUUID(),
                "BANCO_A", UUID.randomUUID(), "A-1", Instant.parse(fecha), tipo, new BigDecimal(monto), "USD",
                "TECNO IMPORT ONLINE", "Tecno Import", new MovimientoNuevo.ContextoGasto(debitos,
                promedio == null ? null : new BigDecimal(promedio)));
    }

    @Test
    void elDebitoDe1850ALasDosDeLaMadrugadaTieneLasTresSenales() {
        UUID idEvento = UUID.randomUUID();
        Optional<MovimientoInusual> r = detector.evaluar(movimiento(idEvento, "DEBITO", "1850.00",
                "2026-12-14T07:17:00Z", 7, "28.16"));

        assertThat(r).isPresent();
        assertThat(r.get().senales()).containsExactly(Senal.MONTO_ATIPICO, Senal.HORARIO_NOCTURNO, Senal.MONTO_ELEVADO);
        assertThat(r.get().vecesPromedio()).isEqualByComparingTo("65.70");
        assertThat(r.get().idEventoOrigen()).isEqualTo(idEvento);
        assertThat(r.get().ocurridoEn()).isEqualTo(Instant.parse("2026-12-17T12:00:00Z"));
    }

    @Test
    void unGastoNormalNoEsInusual() {
        assertThat(detector.evaluar(movimiento(UUID.randomUUID(), "DEBITO", "35.50", "2026-12-14T20:30:00Z", 7, "28.16")))
                .isEmpty();
    }

    @Test
    void losCreditosNuncaSonInusuales() {
        assertThat(detector.evaluar(movimiento(UUID.randomUUID(), "CREDITO", "5000.00", "2026-12-14T07:17:00Z", 7, "28.16")))
                .isEmpty();
    }

    @Test
    void sinHistorialSuficienteNoComparaConElPromedio() {
        Optional<MovimientoInusual> r = detector.evaluar(movimiento(UUID.randomUUID(), "DEBITO", "900.00",
                "2026-12-14T20:30:00Z", 2, "10.00"));

        assertThat(r).isEmpty();
        assertThat(detector.evaluar(movimiento(UUID.randomUUID(), "DEBITO", "1200.00", "2026-12-14T20:30:00Z", 0, null))
                .orElseThrow().senales()).containsExactly(Senal.MONTO_ELEVADO);
    }

    @Test
    void elHorarioNocturnoUsaLaHoraDeEcuador() {
        // 04:59 y 05:00 en Ecuador (UTC-5)
        assertThat(detector.evaluar(movimiento(UUID.randomUUID(), "DEBITO", "20.00", "2026-12-14T09:59:00Z", 7, "28.16"))
                .orElseThrow().senales()).containsExactly(Senal.HORARIO_NOCTURNO);
        assertThat(detector.evaluar(movimiento(UUID.randomUUID(), "DEBITO", "20.00", "2026-12-14T10:00:00Z", 7, "28.16")))
                .isEmpty();
    }

    @Test
    void unMovimientoSoloConFechaNoCuentaComoNocturno() {
        // El banco C informa solo la fecha: 00:00:00 en Ecuador
        assertThat(detector.evaluar(movimiento(UUID.randomUUID(), "DEBITO", "20.00", "2026-12-14T05:00:00Z", 7, "28.16")))
                .isEmpty();
        assertThat(detector.evaluar(movimiento(UUID.randomUUID(), "DEBITO", "20.00", "2026-12-14T05:01:00Z", 7, "28.16"))
                .orElseThrow().senales()).containsExactly(Senal.HORARIO_NOCTURNO);
    }

    @Test
    void elMismoMovimientoSiempreProduceElMismoIdentificador() {
        UUID idEvento = UUID.randomUUID();
        MovimientoNuevo m = movimiento(idEvento, "DEBITO", "1850.00", "2026-12-14T07:17:00Z", 7, "28.16");

        assertThat(detector.evaluar(m).orElseThrow().idEvento()).isEqualTo(detector.evaluar(m).orElseThrow().idEvento());
        assertThatThrownBy(() -> detector.evaluar(new MovimientoNuevo(null, null, 1, null, null, null, null, null, null,
                null, "DEBITO", null, null, null, null, null))).isInstanceOf(IllegalArgumentException.class);
    }
}
