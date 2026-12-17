package ec.udla.fintech.cuentas.integracion.bancoc;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.integracion.AdaptadorBancoHttp;
import ec.udla.fintech.cuentas.integracion.PropiedadesBancos;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Banco C: no tiene API de consultas; publica extractos CSV descargables con autenticación básica.
 * El saldo es el de la última fila del extracto.
 */
@Component
public class AdaptadorBancoC extends AdaptadorBancoHttp {

    private final RestClient cliente;
    private final PropiedadesBancos.BancoC configuracion;

    public AdaptadorBancoC(PropiedadesBancos propiedades, RestClient.Builder builder) {
        this.configuracion = propiedades.c();
        this.cliente = crearCliente(builder, configuracion.url(), propiedades);
    }

    @Override
    public BancoId banco() {
        return BancoId.BANCO_C;
    }

    @Override
    public SaldoBancario consultarSaldo(String numeroCuenta) {
        return descargar(numeroCuenta).saldo();
    }

    @Override
    public List<MovimientoBancario> consultarMovimientos(String numeroCuenta) {
        return descargar(numeroCuenta).movimientos();
    }

    private ExtractoBancoC descargar(String numeroCuenta) {
        String csv = llamar("Descarga del extracto", () -> cliente.get()
                .uri("/extractos/{numero}.csv", numeroCuenta)
                .headers(h -> h.setBasicAuth(configuracion.usuario(), configuracion.clave(), StandardCharsets.UTF_8))
                .retrieve()
                .body(String.class));
        if (csv == null || csv.isBlank()) {
            throw respuestaInvalida("Descarga del extracto: el banco C respondió vacío", null);
        }
        try {
            return LectorExtractoCsv.leer(numeroCuenta, csv, ZONA_ECUADOR);
        } catch (RuntimeException e) {
            throw respuestaInvalida("Extracto CSV del banco C no válido (" + e.getMessage() + ")", e);
        }
    }
}
