package ec.udla.fintech.alertas.persistencia;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Copia local de los consentimientos para detectar movimientos inusuales, actualizada por los eventos de fm.consentimientos. */
@Repository
public class ConsentimientoLocalRepositorio {

    public static final String VIGENTE = "VIGENTE";

    private final JdbcTemplate jdbc;

    public ConsentimientoLocalRepositorio(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> estado(UUID consentimientoId) {
        List<String> estados = jdbc.queryForList("SELECT estado FROM consentimiento_local WHERE consentimiento_id = ?",
                String.class, consentimientoId);
        return estados.stream().findFirst();
    }

    public void insertar(UUID consentimientoId, UUID titularId, String bancoId, String alcance, String estado,
                         LocalDate vigenteHasta, Instant ahora) {
        jdbc.update("""
                INSERT INTO consentimiento_local (consentimiento_id, titular_id, banco_id, alcance, estado,
                                                  vigente_hasta, actualizado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (consentimiento_id) DO NOTHING
                """, consentimientoId, titularId, bancoId, alcance, estado, Date.valueOf(vigenteHasta),
                Timestamp.from(ahora));
    }

    public void terminar(UUID consentimientoId, String estado, Instant ahora) {
        jdbc.update("UPDATE consentimiento_local SET estado = ?, actualizado_en = ? WHERE consentimiento_id = ?",
                estado, Timestamp.from(ahora), consentimientoId);
    }

    /** ¿Algún consentimiento vigente sigue autorizando los movimientos de ese banco? */
    public boolean autorizaMovimientos(UUID titularId, String bancoId, LocalDate hoy) {
        Boolean existe = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM consentimiento_local WHERE titular_id = ? AND banco_id = ?
                                  AND estado = 'VIGENTE' AND vigente_hasta >= ? AND alcance LIKE '%MOVIMIENTOS%')
                """, Boolean.class, titularId, bancoId, hoy);
        return Boolean.TRUE.equals(existe);
    }


}
