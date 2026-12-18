package ec.udla.fintech.notificador;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Textos de la notificación; no incluyen números de cuenta. */
final class Textos {

    static final String TITULO = "Movimiento inusual en tu cuenta";
    private static final Locale ECUADOR = Locale.forLanguageTag("es-EC");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.of("America/Guayaquil"));

    private Textos() {
    }

    static String importe(AlertaCreada a) {
        return String.format(ECUADOR, "%,.2f %s", a.monto(), a.moneda());
    }

    static String resumen(AlertaCreada a) {
        return importe(a) + (a.comercio() == null ? "" : " en " + a.comercio()) + ". Revisa la alerta en la app.";
    }

    static String correo(AlertaCreada a, String nombre) {
        String saludo = nombre == null || nombre.isBlank() ? "Hola" : "Hola, " + nombre;
        return saludo + ":\n\n"
                + "Detectamos un movimiento inusual en una de tus cuentas.\n\n"
                + "Importe: " + importe(a) + "\n"
                + (a.comercio() == null ? "" : "Comercio: " + a.comercio() + "\n")
                + (a.fechaMovimiento() == null ? "" : "Fecha: " + FECHA.format(a.fechaMovimiento()) + "\n")
                + "Motivo: " + a.motivo() + "\n\n"
                + "Si reconoces el movimiento, márcalo como tuyo en la app. Si no lo reconoces, comunícate de inmediato "
                + "con tu banco.\n\n"
                + "Recibes este correo porque activaste las alertas de movimientos inusuales.";
    }
}
