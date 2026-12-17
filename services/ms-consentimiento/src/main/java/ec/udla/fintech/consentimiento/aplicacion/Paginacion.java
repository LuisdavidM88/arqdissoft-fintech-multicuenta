package ec.udla.fintech.consentimiento.aplicacion;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Páginas del contrato: pagina desde 1, tamanoPagina entre 1 y 100. */
public final class Paginacion {

    private Paginacion() {
    }

    public static Pageable de(int pagina, int tamanoPagina) {
        if (pagina < 1) {
            throw new IllegalArgumentException("pagina debe ser 1 o mayor");
        }
        if (tamanoPagina < 1 || tamanoPagina > 100) {
            throw new IllegalArgumentException("tamanoPagina debe estar entre 1 y 100");
        }
        return PageRequest.of(pagina - 1, tamanoPagina);
    }
}
