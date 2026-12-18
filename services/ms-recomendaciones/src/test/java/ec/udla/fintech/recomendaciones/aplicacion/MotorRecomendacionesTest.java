package ec.udla.fintech.recomendaciones.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import ec.udla.fintech.recomendaciones.dominio.Clasificacion;
import ec.udla.fintech.recomendaciones.dominio.Clasificador;
import ec.udla.fintech.recomendaciones.dominio.Estrategia;
import org.junit.jupiter.api.Test;

class MotorRecomendacionesTest {

    private final PropiedadesRecomendaciones propiedades = new PropiedadesRecomendaciones(30, new BigDecimal("0.20"),
            new BigDecimal("0.50"), new BigDecimal("100.00"), 3, new BigDecimal("15.00"), 5,
            new PropiedadesRecomendaciones.Recalculo(2000, 20), new PropiedadesRecomendaciones.Cache(Duration.ofMinutes(10)),
            new PropiedadesRecomendaciones.Retencion(90, 24, "0 30 3 * * *"));
    private final MotorRecomendaciones motor = new MotorRecomendaciones(
            List.of(new SuscripcionDuplicada(), new GastoRecurrente(propiedades), new MetaAhorro(propiedades)), propiedades);

    /** Los movimientos de diciembre de los tres bancos simulados. */
    static List<MovimientoAnalizado> datosDeLosBancosSimulados() {
        List<MovimientoAnalizado> m = new ArrayList<>();
        credito(m, "BANCO_A", "2026-12-01T14:05:00Z", "1450.00", "ACREDITACION NOMINA");
        debito(m, "BANCO_A", "2026-12-02T23:22:00Z", "86.45", "SUPERMAXI EL BOSQUE");
        debito(m, "BANCO_A", "2026-12-03T12:10:00Z", "10.99", "NETFLIX.COM");
        debito(m, "BANCO_A", "2026-12-06T02:40:00Z", "7.80", "UBER TRIP");
        debito(m, "BANCO_A", "2026-12-07T13:15:00Z", "25.00", "PRIMAX GASOLINERA");
        debito(m, "BANCO_A", "2026-12-09T17:00:00Z", "5.99", "SPOTIFY P1A2B3");
        debito(m, "BANCO_A", "2026-12-11T00:31:00Z", "18.60", "FYBECA CCI");
        debito(m, "BANCO_A", "2026-12-12T16:47:00Z", "42.30", "KYWI CUMBAYA");
        debito(m, "BANCO_A", "2026-12-14T07:17:00Z", "1850.00", "TECNO IMPORT ONLINE");
        debito(m, "BANCO_A", "2026-12-15T22:05:00Z", "73.10", "SUPERMAXI EL BOSQUE");
        debito(m, "BANCO_B", "2026-12-01T15:12:00Z", "32.48", "PAGO CNT INTERNET FIJO");
        debito(m, "BANCO_B", "2026-12-03T12:11:00Z", "10.99", "NETFLIX.COM SUSCRIPCION");
        debito(m, "BANCO_B", "2026-12-04T20:40:00Z", "28.75", "EMPRESA ELECTRICA QUITO");
        credito(m, "BANCO_B", "2026-12-06T14:00:00Z", "200.00", "TRANSFERENCIA RECIBIDA");
        debito(m, "BANCO_B", "2026-12-09T00:55:00Z", "112.40", "MEGAMAXI SCALA");
        debito(m, "BANCO_B", "2026-12-12T01:02:00Z", "8.99", "DISNEY PLUS");
        debito(m, "BANCO_B", "2026-12-13T18:30:00Z", "60.00", "RETIRO CAJERO AUTOMATICO");
        debito(m, "BANCO_B", "2026-12-16T02:18:00Z", "14.50", "KFC QUICENTRO");
        debito(m, "BANCO_C", "2026-12-02T05:00:00Z", "12.40", "FARMACIAS CRUZ AZUL");
        debito(m, "BANCO_C", "2026-12-05T05:00:00Z", "5.99", "SPOTIFY PREMIUM");
        credito(m, "BANCO_C", "2026-12-07T05:00:00Z", "150.00", "DEPOSITO EN EFECTIVO");
        debito(m, "BANCO_C", "2026-12-09T05:00:00Z", "300.00", "PAGO TARJETA DE CREDITO");
        debito(m, "BANCO_C", "2026-12-12T05:00:00Z", "9.50", "CINEMARK QUICENTRO");
        debito(m, "BANCO_C", "2026-12-14T05:00:00Z", "35.00", "GIMNASIO BODY FIT");
        debito(m, "BANCO_C", "2026-12-16T05:00:00Z", "54.20", "SUPERMAXI LA Y");
        return m;
    }

    @Test
    void conLosTresBancosDetectaDuplicadosYSuscripcionesYProponeSepararLaMeta() {
        List<Propuesta> propuestas = motor.evaluar(datosDeLosBancosSimulados());

        assertThat(propuestas).extracting(Propuesta::clave).containsExactly(
                "META_AHORRO:20", "SUSCRIPCION_DUPLICADA:netflix", "SUSCRIPCION_DUPLICADA:spotify",
                "GASTO_RECURRENTE:suscripciones");
        Propuesta meta = propuestas.get(0);
        assertThat(meta.estrategia()).isEqualTo(Estrategia.META_AHORRO);
        assertThat(meta.titulo()).isEqualTo("Separa 360,00 USD apenas recibas tus ingresos");
        assertThat(meta.descripcion()).isEqualTo("En los últimos 30 días ingresaron 1.800,00 USD y gastaste 955,43 USD "
                + "(sin contar un gasto extraordinario de 1.850,00 USD), así que te quedaron 844,57 USD (47 %). "
                + "Programar una transferencia automática del 20 % a una cuenta de ahorros asegura ese dinero antes de "
                + "gastarlo.");
        assertThat(meta.ahorroMensual()).isEqualByComparingTo("360.00");

        Propuesta netflix = propuestas.get(1);
        assertThat(netflix.titulo()).isEqualTo("Pagas Netflix en dos bancos");
        assertThat(netflix.descripcion()).isEqualTo("Este mes se cobró Netflix en el Banco A (10,99 USD) y en el "
                + "Banco B (10,99 USD). Si es la misma suscripción, quédate con una y ahorras 10,99 USD al mes.");
        assertThat(netflix.ahorroMensual()).isEqualByComparingTo("10.99");

        Propuesta suscripciones = propuestas.get(3);
        assertThat(suscripciones.titulo()).isEqualTo("Tienes 3 suscripciones que suman 42,95 USD al mes");
        assertThat(suscripciones.descripcion()).isEqualTo("Cada mes se cobran Disney+, Netflix y Spotify (5 cobros). "
                + "Revisa cuáles usas de verdad: cancelar solo Spotify ya te ahorra 5,99 USD al mes.");
    }

    @Test
    void conUnSoloBancoNoHayDuplicados() {
        List<Propuesta> propuestas = motor.evaluar(datosDeLosBancosSimulados().stream()
                .filter(m -> m.bancoId().equals("BANCO_A")).toList());

        assertThat(propuestas).extracting(Propuesta::estrategia).doesNotContain(Estrategia.SUSCRIPCION_DUPLICADA);
        assertThat(propuestas).extracting(Propuesta::clave).containsExactly("META_AHORRO:20");
    }

    @Test
    void siAhorraMenosDelVeintePorCientoIndicaCuantoRecortar() {
        List<MovimientoAnalizado> m = new ArrayList<>();
        credito(m, "BANCO_A", "2026-12-01T14:00:00Z", "1000.00", "ACREDITACION NOMINA");
        debito(m, "BANCO_A", "2026-12-02T14:00:00Z", "500.00", "PAGO TARJETA DE CREDITO");
        debito(m, "BANCO_A", "2026-12-03T14:00:00Z", "380.00", "SUPERMAXI EL BOSQUE");

        List<Propuesta> propuestas = motor.evaluar(m);

        assertThat(propuestas).hasSize(1);
        assertThat(propuestas.getFirst().titulo()).isEqualTo("Te faltan 80,00 USD para ahorrar el 20 % de tus ingresos");
        assertThat(propuestas.getFirst().descripcion()).isEqualTo("En los últimos 30 días ingresaron 1.000,00 USD y "
                + "gastaste 880,00 USD. Recortar 80,00 USD al mes en gastos variables te lleva a la meta de 200,00 USD.");
        assertThat(propuestas.getFirst().ahorroMensual()).isEqualByComparingTo("80.00");
    }

    @Test
    void muchasComprasPequenasSonUnGastoRecurrente() {
        List<MovimientoAnalizado> m = new ArrayList<>();
        for (int dia = 1; dia <= 6; dia++) {
            debito(m, "BANCO_B", "2026-12-0" + dia + "T15:00:00Z", "8.50", "UBER TRIP");
        }
        debito(m, "BANCO_B", "2026-12-07T15:00:00Z", "12.00", "KFC QUICENTRO");
        debito(m, "BANCO_B", "2026-12-08T15:00:00Z", "40.00", "KFC QUICENTRO");   // no es pequeña

        List<Propuesta> propuestas = motor.evaluar(m);

        assertThat(propuestas).hasSize(1);
        Propuesta p = propuestas.getFirst();
        assertThat(p.clave()).isEqualTo("GASTO_RECURRENTE:compras-pequenas");
        assertThat(p.titulo()).isEqualTo("7 compras pequeñas suman 63,00 USD");
        assertThat(p.descripcion()).isEqualTo("En los últimos 30 días hiciste 7 compras de menos de 15,00 USD en "
                + "comida y transporte. Reducirlas a la mitad te ahorra unos 31,50 USD al mes.");
        assertThat(p.ahorroMensual()).isEqualByComparingTo("31.50");
    }

    @Test
    void laVentanaTerminaEnElMovimientoMasReciente() {
        List<MovimientoAnalizado> m = new ArrayList<>(datosDeLosBancosSimulados());
        // Un cobro de hace más de 30 días respecto al último movimiento no cuenta
        debito(m, "BANCO_C", "2026-11-10T15:00:00Z", "8.99", "DISNEY PLUS");

        Periodo periodo = motor.periodo(m);

        assertThat(periodo.hasta()).isEqualTo(Instant.parse("2026-12-16T05:00:00Z"));
        assertThat(periodo.movimientos()).hasSize(25);
        assertThat(motor.evaluar(List.of())).isEmpty();
    }

    private static void debito(List<MovimientoAnalizado> m, String banco, String fecha, String monto, String texto) {
        agregar(m, "DEBITO", banco, fecha, monto, texto);
    }

    private static void credito(List<MovimientoAnalizado> m, String banco, String fecha, String monto, String texto) {
        agregar(m, "CREDITO", banco, fecha, monto, texto);
    }

    private static void agregar(List<MovimientoAnalizado> m, String tipo, String banco, String fecha, String monto,
                                String texto) {
        Clasificacion c = Clasificador.clasificar(tipo, null, texto);
        m.add(new MovimientoAnalizado(banco, Instant.parse(fecha), "DEBITO".equals(tipo), new BigDecimal(monto), null,
                c.categoria(), c.servicio()));
    }
}
