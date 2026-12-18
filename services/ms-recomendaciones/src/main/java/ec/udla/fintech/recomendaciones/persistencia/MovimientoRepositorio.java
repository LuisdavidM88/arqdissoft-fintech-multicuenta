package ec.udla.fintech.recomendaciones.persistencia;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.aplicacion.MovimientoAnalizado;
import ec.udla.fintech.recomendaciones.dominio.Categoria;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Movimientos recibidos por eventos. Las consultas del motor y del tablero solo devuelven los de bancos con un
 * consentimiento vigente para recomendar ahorro que incluya MOVIMIENTOS (limitación de finalidad, LOPDP).
 */
@Repository
public class MovimientoRepositorio {

    /** Bancos del titular que hoy autorizan usar sus movimientos para recomendar ahorro. */
    private static final String AUTORIZADO = """
            EXISTS (SELECT 1 FROM consentimiento_local c
                     WHERE c.titular_id = m.titular_id AND c.banco_id = m.banco_id AND c.estado = 'VIGENTE'
                       AND c.vigente_hasta >= ? AND c.alcance LIKE '%MOVIMIENTOS%')
            """;

    private final JdbcTemplate jdbc;

    public MovimientoRepositorio(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Devuelve false si el movimiento o el evento ya estaban registrados (consumidor idempotente). */
    public boolean insertar(UUID movimientoId, UUID idEvento, UUID titularId, String bancoId, Instant fecha, String tipo,
                            BigDecimal monto, String moneda, String comercio, Categoria categoria, String servicio,
                            Instant recibidoEn) {
        return jdbc.update("""
                INSERT INTO movimiento (movimiento_id, id_evento, titular_id, banco_id, fecha, tipo, monto, moneda,
                                        comercio, categoria, servicio, recibido_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, movimientoId, idEvento, titularId, bancoId, Timestamp.from(fecha), tipo, monto, moneda, comercio,
                categoria.name(), servicio, Timestamp.from(recibidoEn)) == 1;
    }

    public List<MovimientoAnalizado> autorizados(UUID titularId, LocalDate hoy) {
        return jdbc.query("SELECT * FROM movimiento m WHERE m.titular_id = ? AND " + AUTORIZADO + " ORDER BY m.fecha",
                (rs, i) -> new MovimientoAnalizado(rs.getString("banco_id"), rs.getTimestamp("fecha").toInstant(),
                        "DEBITO".equals(rs.getString("tipo")), rs.getBigDecimal("monto"), rs.getString("comercio"),
                        Categoria.valueOf(rs.getString("categoria")), rs.getString("servicio")),
                titularId, hoy);
    }

    /** Débitos autorizados entre dos instantes, agrupados por categoría. */
    public List<GastoCategoria> gastosPorCategoria(UUID titularId, Instant desde, Instant hasta, LocalDate hoy) {
        return jdbc.query("""
                SELECT m.categoria, SUM(m.monto) AS total FROM movimiento m
                 WHERE m.titular_id = ? AND m.tipo = 'DEBITO' AND m.fecha >= ? AND m.fecha < ? AND
                """ + AUTORIZADO + " GROUP BY m.categoria ORDER BY total DESC, m.categoria",
                (rs, i) -> new GastoCategoria(rs.getString("categoria"), rs.getBigDecimal("total")),
                titularId, Timestamp.from(desde), Timestamp.from(hasta), hoy);
    }

    public int eliminarDeBanco(UUID titularId, String bancoId) {
        return jdbc.update("DELETE FROM movimiento WHERE titular_id = ? AND banco_id = ?", titularId, bancoId);
    }

    public long contar(UUID titularId) {
        Long n = jdbc.queryForObject("SELECT count(*) FROM movimiento WHERE titular_id = ?", Long.class, titularId);
        return n == null ? 0 : n;
    }

    /** Retención: borra lo que superó el plazo; devuelve los titulares afectados para recalcularlos. */
    public List<UUID> eliminarAnterioresA(Instant limite) {
        return jdbc.queryForList("DELETE FROM movimiento WHERE fecha < ? RETURNING titular_id", UUID.class,
                Timestamp.from(limite)).stream().distinct().toList();
    }

    /**
     * Movimientos que llegaron antes que su consentimiento y nunca recibieron uno vigente para esta finalidad:
     * no se conservan más allá del plazo de gracia.
     */
    public int eliminarSinConsentimiento(Instant recibidosAntesDe, LocalDate hoy) {
        return jdbc.update("DELETE FROM movimiento m WHERE m.recibido_en < ? AND NOT " + AUTORIZADO,
                Timestamp.from(recibidosAntesDe), hoy);
    }

    public record GastoCategoria(String categoria, BigDecimal total) {
    }
}
