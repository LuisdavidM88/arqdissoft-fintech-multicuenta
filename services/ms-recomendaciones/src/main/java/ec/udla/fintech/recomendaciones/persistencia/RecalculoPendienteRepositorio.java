package ec.udla.fintech.recomendaciones.persistencia;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Cola de trabajo en PostgreSQL: un titular con datos nuevos queda marcado una sola vez, aunque lleguen muchos
 * movimientos. SKIP LOCKED permite varias réplicas del servicio sin que dos recalculen al mismo titular.
 */
@Repository
public class RecalculoPendienteRepositorio {

    private final JdbcTemplate jdbc;

    public RecalculoPendienteRepositorio(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void marcar(UUID titularId, Instant ahora) {
        jdbc.update("INSERT INTO recalculo_pendiente (titular_id, solicitado_en) VALUES (?, ?) ON CONFLICT DO NOTHING",
                titularId, Timestamp.from(ahora));
    }

    /** Toma y borra el pendiente más antiguo; debe llamarse dentro de la transacción que hace el recálculo. */
    public Optional<UUID> tomarSiguiente() {
        List<UUID> tomado = jdbc.queryForList("""
                DELETE FROM recalculo_pendiente WHERE titular_id =
                  (SELECT titular_id FROM recalculo_pendiente ORDER BY solicitado_en FOR UPDATE SKIP LOCKED LIMIT 1)
                RETURNING titular_id
                """, UUID.class);
        return tomado.stream().findFirst();
    }

    public long contar() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM recalculo_pendiente", Long.class);
        return n == null ? 0 : n;
    }
}
