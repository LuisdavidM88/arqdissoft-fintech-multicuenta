package ec.udla.fintech.alertas.dominio;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Canales de notificación: push y correo. Se guardan como texto ("push,correo"). */
public final class Canales {

    public static final String PUSH = "push";
    public static final String CORREO = "correo";
    public static final List<String> TODOS = List.of(PUSH, CORREO);

    private Canales() {
    }

    public static Set<String> validar(Collection<String> canales) {
        if (canales == null || canales.isEmpty()) {
            throw new IllegalArgumentException("canales: indica al menos push o correo");
        }
        Set<String> resultado = new LinkedHashSet<>();
        for (String canal : TODOS) {
            if (canales.contains(canal)) {
                resultado.add(canal);
            }
        }
        if (resultado.size() != Set.copyOf(canales).size()) {
            throw new IllegalArgumentException("canales: solo se admiten push y correo");
        }
        return resultado;
    }

    public static String aTexto(Collection<String> canales) {
        return String.join(",", canales);
    }

    public static List<String> desdeTexto(String texto) {
        return texto == null || texto.isBlank() ? List.of() : List.of(texto.split(","));
    }
}
