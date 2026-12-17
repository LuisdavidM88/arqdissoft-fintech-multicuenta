package ec.udla.fintech.consentimiento.aplicacion;

import ec.udla.fintech.consentimiento.dominio.Rol;

import java.util.UUID;

/** Usuario que hace la petición, tal como lo identifica el API Gateway. */
public record Usuario(UUID id, Rol rol) {

    public boolean esSoporte() {
        return rol == Rol.SOPORTE;
    }

    /** Cómo aparece en la auditoría: "titular" si actúa sobre sus propios datos, "soporte:{id}" si es un analista. */
    public String actor() {
        return esSoporte() ? "soporte:" + id : "titular";
    }
}
