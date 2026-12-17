package ec.udla.fintech.cuentas.integracion.bancoc;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import static ec.udla.fintech.cuentas.integracion.FormatosBancarios.decimalLatino;

/**
 * Traduce el extracto CSV del banco C (separador ";", decimales con coma, fechas dd-MM-yyyy) al modelo
 * común. El banco no entrega identificadores de movimiento, así que se calcula uno estable con un hash
 * de la fila; así la misma fila nunca se registra dos veces.
 */
final class LectorExtractoCsv {

    static final String CABECERA = "fecha;descripcion;debito;credito;saldo";
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    /** Ecuador usa dólares y el extracto no informa la moneda. */
    private static final String MONEDA = "USD";

    private LectorExtractoCsv() {
    }

    static ExtractoBancoC leer(String numeroCuenta, String contenido, ZoneId zona) {
        String[] lineas = contenido.strip().split("\\R");
        if (lineas.length == 0 || !CABECERA.equals(lineas[0].strip().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("La cabecera del extracto no es la esperada");
        }
        List<MovimientoBancario> movimientos = new ArrayList<>();
        BigDecimal ultimoSaldo = null;
        LocalDate ultimaFecha = null;
        for (int i = 1; i < lineas.length; i++) {
            String linea = lineas[i].strip();
            if (linea.isEmpty()) {
                continue;
            }
            String[] campos = linea.split(";", -1);
            if (campos.length != 5) {
                throw new IllegalArgumentException("La fila " + (i + 1) + " no tiene 5 columnas");
            }
            LocalDate fecha = LocalDate.parse(campos[0].strip(), FORMATO_FECHA);
            String descripcion = campos[1].strip();
            BigDecimal debito = opcional(campos[2]);
            BigDecimal credito = opcional(campos[3]);
            ultimoSaldo = decimalLatino(campos[4]);
            ultimaFecha = fecha;
            if (debito == null && credito == null) {
                continue; // fila informativa, por ejemplo "SALDO ANTERIOR"
            }
            if (debito != null && credito != null) {
                throw new IllegalArgumentException("La fila " + (i + 1) + " tiene débito y crédito a la vez");
            }
            TipoMovimiento tipo = debito != null ? TipoMovimiento.DEBITO : TipoMovimiento.CREDITO;
            movimientos.add(new MovimientoBancario(
                    idEstable(numeroCuenta, linea),
                    BancoId.BANCO_C,
                    fecha.atStartOfDay(zona).toInstant(),
                    tipo,
                    new Dinero(debito != null ? debito : credito, MONEDA),
                    descripcion,
                    null));
        }
        if (ultimoSaldo == null) {
            throw new IllegalArgumentException("El extracto no tiene filas");
        }
        Dinero saldo = new Dinero(ultimoSaldo, MONEDA);
        return new ExtractoBancoC(
                new SaldoBancario(BancoId.BANCO_C, null, saldo, saldo, ultimaFecha.atStartOfDay(zona).toInstant()),
                List.copyOf(movimientos));
    }

    private static BigDecimal opcional(String campo) {
        return campo == null || campo.isBlank() ? null : decimalLatino(campo);
    }

    static String idEstable(String numeroCuenta, String fila) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] hash = sha.digest((numeroCuenta + "|" + fila).getBytes(StandardCharsets.UTF_8));
            return "C-" + HexFormat.of().formatHex(hash).substring(0, 24);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
