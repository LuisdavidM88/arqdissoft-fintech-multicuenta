package ec.udla.fintech.alertas.aplicacion;

import ec.udla.fintech.alertas.dominio.Canales;
import ec.udla.fintech.alertas.dominio.TipoRegla;
import ec.udla.fintech.alertas.persistencia.Regla;
import ec.udla.fintech.alertas.persistencia.ReglaRepositorio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

/** Reglas de alerta del usuario. */
@Service
public class ServicioReglas {

    private static final int MAXIMO_REGLAS = 20;

    private final ReglaRepositorio reglas;
    private final Clock reloj;

    public ServicioReglas(ReglaRepositorio reglas, Clock reloj) {
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<Regla> listar(UUID titularId) {
        return reglas.findByTitularIdOrderByCreadaEn(titularId);
    }

    @Transactional
    public Regla crear(UUID titularId, ConfiguracionRegla configuracion) {
        if (reglas.findByTitularIdOrderByCreadaEn(titularId).size() >= MAXIMO_REGLAS) {
            throw new ConflictoException("DEMASIADAS_REGLAS", "Puedes tener hasta " + MAXIMO_REGLAS + " reglas.");
        }
        Regla regla = Regla.nueva(titularId, reloj.instant());
        aplicar(regla, configuracion);
        return reglas.save(regla);
    }

    @Transactional
    public Regla reemplazar(UUID titularId, UUID reglaId, ConfiguracionRegla configuracion) {
        Regla regla = obtener(titularId, reglaId);
        aplicar(regla, configuracion);
        return regla;
    }

    @Transactional
    public void eliminar(UUID titularId, UUID reglaId) {
        reglas.delete(obtener(titularId, reglaId));
    }

    private Regla obtener(UUID titularId, UUID reglaId) {
        return reglas.findByIdAndTitularId(reglaId, titularId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la regla " + reglaId));
    }

    private static void aplicar(Regla regla, ConfiguracionRegla c) {
        if (c.tipo() == null) {
            throw new IllegalArgumentException("tipo es obligatorio");
        }
        LocalTime desde = null;
        LocalTime hasta = null;
        if (c.tipo() == TipoRegla.MONTO_MAXIMO
                && (c.montoMaximo() == null || c.montoMaximo().compareTo(new BigDecimal("0.01")) < 0)) {
            throw new IllegalArgumentException("montoMaximo: obligatorio y mayor a 0 para MONTO_MAXIMO");
        }
        if (c.tipo() == TipoRegla.HORARIO) {
            desde = hora("horaDesde", c.horaDesde());
            hasta = hora("horaHasta", c.horaHasta());
            if (desde.equals(hasta)) {
                throw new IllegalArgumentException("horaDesde y horaHasta deben ser distintas");
            }
        }
        regla.configurar(c.tipo(), c.montoMaximo(), desde, hasta, Canales.validar(c.canales()),
                c.activa() == null || c.activa());
    }

    private static LocalTime hora(String campo, String valor) {
        if (valor == null) {
            throw new IllegalArgumentException(campo + ": obligatorio para HORARIO");
        }
        try {
            return LocalTime.parse(valor);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(campo + ": usa el formato HH:mm");
        }
    }

    /** Datos de una regla tal como llegan de la API. */
    public record ConfiguracionRegla(TipoRegla tipo, BigDecimal montoMaximo, String horaDesde, String horaHasta,
                                     List<String> canales, Boolean activa) {
    }
}
