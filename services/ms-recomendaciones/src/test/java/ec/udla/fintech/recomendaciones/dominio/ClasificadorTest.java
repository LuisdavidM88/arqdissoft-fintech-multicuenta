package ec.udla.fintech.recomendaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ClasificadorTest {

    @ParameterizedTest(name = "{1} / {2} → {3}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "DEBITO  | Netflix | NETFLIX.COM               | SUSCRIPCIONES     | Netflix",
            "DEBITO  | -       | NETFLIX.COM SUSCRIPCION   | SUSCRIPCIONES     | Netflix",
            "DEBITO  | -       | SPOTIFY PREMIUM           | SUSCRIPCIONES     | Spotify",
            "DEBITO  | -       | DISNEY PLUS               | SUSCRIPCIONES     | Disney+",
            "DEBITO  | -       | MEGAMAXI SCALA            | ALIMENTACION      | -",
            "DEBITO  | -       | PAGO CNT INTERNET FIJO    | SERVICIOS_BASICOS | -",
            "DEBITO  | -       | EMPRESA ELÉCTRICA QUITO   | SERVICIOS_BASICOS | -",
            "DEBITO  | -       | KFC QUICENTRO             | RESTAURANTES      | -",
            "DEBITO  | Uber    | UBER TRIP                 | TRANSPORTE        | -",
            "DEBITO  | -       | RETIRO CAJERO AUTOMATICO  | EFECTIVO          | -",
            "DEBITO  | -       | PAGO TARJETA DE CREDITO   | DEUDAS            | -",
            "DEBITO  | -       | GIMNASIO BODY FIT         | BIENESTAR         | -",
            "DEBITO  | -       | CINEMARK QUICENTRO        | ENTRETENIMIENTO   | -",
            "DEBITO  | -       | TRAMITE NOTARIA           | OTROS             | -",
            "CREDITO | -       | ACREDITACION NOMINA       | INGRESO           | -",
            "CREDITO | -       | DEVOLUCION NETFLIX        | INGRESO           | -"})
    void clasificaPorPalabrasCompletas(String tipo, String comercio, String descripcion, Categoria categoria,
                                       String servicio) {
        Clasificacion c = Clasificador.clasificar(tipo, comercio, descripcion);
        assertThat(c.categoria()).isEqualTo(categoria);
        assertThat(c.servicio()).isEqualTo(servicio);
    }

    @org.junit.jupiter.api.Test
    void unaPalabraDentroDeOtraNoCuenta() {
        // "tia" no se reconoce dentro de otra palabra; "spa" sí cuando está sola
        assertThat(Clasificador.clasificar("DEBITO", null, "DISTRIBUIDORA PATIAS").categoria()).isEqualTo(Categoria.OTROS);
        assertThat(Clasificador.clasificar("DEBITO", null, "ACTIVA SPA").categoria()).isEqualTo(Categoria.BIENESTAR);
    }
}
