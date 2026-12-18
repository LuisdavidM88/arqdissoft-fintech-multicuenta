package ec.udla.fintech.alertas.persistencia;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Comercios que el usuario reconoció como suyos. El nombre se normaliza para comparar sin mayúsculas ni espacios extra. */
@Repository
public class ComerciosReconocidos {

    private final JdbcTemplate jdbc;

    public ComerciosReconocidos(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static String normalizar(String comercio) {
        return comercio == null ? null : comercio.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public void reconocer(UUID titularId, String comercio, Instant ahora) {
        String nombre = normalizar(comercio);
        if (nombre == null || nombre.isEmpty()) {
            return;
        }
        jdbc.update("insert into comercio_reconocido (titular_id, comercio, reconocido_en) values (?, ?, ?) "
                + "on conflict do nothing", titularId, nombre, Timestamp.from(ahora));
    }

    public boolean esReconocido(UUID titularId, String comercio) {
        String nombre = normalizar(comercio);
        if (nombre == null || nombre.isEmpty()) {
            return false;
        }
        Integer n = jdbc.queryForObject("select count(*) from comercio_reconocido where titular_id = ? and comercio = ?",
                Integer.class, titularId, nombre);
        return n != null && n > 0;
    }

    public int eliminarDeTitular(UUID titularId) {
        return jdbc.update("delete from comercio_reconocido where titular_id = ?", titularId);
    }
}
