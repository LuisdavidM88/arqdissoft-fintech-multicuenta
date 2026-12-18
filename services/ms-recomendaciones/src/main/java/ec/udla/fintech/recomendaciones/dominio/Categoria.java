package ec.udla.fintech.recomendaciones.dominio;

/** Categorías de gasto del tablero. Las discrecionales son las que el usuario puede recortar con más facilidad. */
public enum Categoria {
    INGRESO(false),
    ALIMENTACION(false),
    RESTAURANTES(true),
    SUSCRIPCIONES(true),
    TRANSPORTE(true),
    SERVICIOS_BASICOS(false),
    SALUD(false),
    HOGAR(false),
    ENTRETENIMIENTO(true),
    BIENESTAR(true),
    EFECTIVO(false),
    DEUDAS(false),
    COMPRAS(true),
    OTROS(false);

    private final boolean discrecional;

    Categoria(boolean discrecional) {
        this.discrecional = discrecional;
    }

    public boolean esDiscrecional() {
        return discrecional;
    }
}
