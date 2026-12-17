package ec.udla.fintech.consentimiento.aplicacion;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.consentimiento.persistencia.Consentimiento;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Datos del titular para el derecho de acceso y portabilidad.
 *
 * @param cuentas cuentas que entrega el servicio de cuentas; null si ese servicio no respondió
 */
public record DatosTitular(UUID titularId, String nombre, String correo, String telefono,
                           List<Consentimiento> consentimientos, List<JsonNode> cuentas, Instant generadoEn) {

    public boolean completos() {
        return cuentas != null;
    }
}
