package ec.udla.fintech.recomendaciones.dominio;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Asigna una categoría a cada movimiento a partir del comercio y la descripción que normalizó el servicio de cuentas.
 * Las palabras clave se comparan como palabras completas sobre el texto sin tildes ni signos, en orden: la primera
 * que coincide gana. Los créditos son siempre ingresos.
 */
public final class Clasificador {

    private record Regla(Categoria categoria, List<String> palabras) {
    }

    /** Suscripciones reconocidas: palabra clave → nombre que se muestra al usuario. */
    private static final Map<String, String> SERVICIOS = Map.of(
            "netflix", "Netflix",
            "spotify", "Spotify",
            "disney", "Disney+",
            "youtube premium", "YouTube Premium",
            "prime video", "Prime Video",
            "hbo", "Max",
            "deezer", "Deezer",
            "apple com", "Apple");

    private static final List<Regla> REGLAS = List.of(
            new Regla(Categoria.RESTAURANTES, List.of("kfc", "mcdonalds", "mcdonald", "burger king", "pizza", "pizzeria",
                    "restaurante", "rappi", "pedidos ya", "starbucks", "juan valdez", "cafeteria")),
            new Regla(Categoria.ALIMENTACION, List.of("supermaxi", "megamaxi", "mi comisariato", "tia", "santa maria",
                    "aki", "gran aki", "coral hipermercados", "tuti")),
            new Regla(Categoria.TRANSPORTE, List.of("uber", "cabify", "didi", "indrive", "primax", "gasolinera", "terpel",
                    "petroecuador", "peaje")),
            new Regla(Categoria.SERVICIOS_BASICOS, List.of("cnt", "empresa electrica", "epmaps", "agua potable", "claro",
                    "movistar", "tuenti", "netlife", "internet")),
            new Regla(Categoria.SALUD, List.of("fybeca", "farmacia", "farmacias", "cruz azul", "sana sana", "medicity",
                    "clinica", "hospital")),
            new Regla(Categoria.HOGAR, List.of("kywi", "ferrisariato", "sukasa", "pycca")),
            new Regla(Categoria.ENTRETENIMIENTO, List.of("cinemark", "supercines", "cine", "teatro")),
            new Regla(Categoria.BIENESTAR, List.of("gimnasio", "gym", "body fit", "spa")),
            new Regla(Categoria.EFECTIVO, List.of("retiro", "cajero")),
            new Regla(Categoria.DEUDAS, List.of("pago tarjeta", "prestamo", "cuota")),
            new Regla(Categoria.COMPRAS, List.of("tecno", "import", "amazon", "mercado libre", "de prati", "etafashion",
                    "store", "tienda")));

    private Clasificador() {
    }

    public static Clasificacion clasificar(String tipo, String comercio, String descripcion) {
        if ("CREDITO".equals(tipo)) {
            return new Clasificacion(Categoria.INGRESO, null);
        }
        String texto = normalizar((comercio == null ? "" : comercio) + " " + (descripcion == null ? "" : descripcion));
        for (Map.Entry<String, String> servicio : SERVICIOS.entrySet()) {
            if (contiene(texto, servicio.getKey())) {
                return new Clasificacion(Categoria.SUSCRIPCIONES, servicio.getValue());
            }
        }
        for (Regla regla : REGLAS) {
            for (String palabra : regla.palabras()) {
                if (contiene(texto, palabra)) {
                    return new Clasificacion(regla.categoria(), null);
                }
            }
        }
        return new Clasificacion(Categoria.OTROS, null);
    }

    /** Minúsculas, sin tildes y con un espacio en lugar de cada signo, rodeado de espacios. */
    static String normalizar(String texto) {
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return " " + sinTildes.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim() + " ";
    }

    private static boolean contiene(String texto, String palabra) {
        return texto.contains(" " + palabra + " ");
    }
}
