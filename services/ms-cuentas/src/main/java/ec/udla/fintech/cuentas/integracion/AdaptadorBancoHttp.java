package ec.udla.fintech.cuentas.integracion;

import ec.udla.fintech.cuentas.dominio.BancoNoDisponibleException;
import ec.udla.fintech.cuentas.dominio.CredencialesBancoRechazadasException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.IntegracionBancariaException;
import ec.udla.fintech.cuentas.dominio.RespuestaBancoInvalidaException;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.ZoneId;
import java.util.function.Supplier;

/**
 * Base común de los adaptadores HTTP: crea el cliente con tiempos de espera y traduce los errores
 * técnicos (HTTP, red) a excepciones del dominio, para que todos los bancos fallen de la misma forma.
 */
public abstract class AdaptadorBancoHttp implements AdaptadorBanco {

    /** Los bancos B y C informan fechas sin zona horaria; se interpretan en hora de Ecuador. */
    protected static final ZoneId ZONA_ECUADOR = ZoneId.of("America/Guayaquil");

    protected static RestClient crearCliente(RestClient.Builder base, String url, PropiedadesBancos propiedades) {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(propiedades.tiempoConexion())
                .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(propiedades.tiempoLectura());
        return base.clone().baseUrl(url).requestFactory(fabrica).build();
    }

    protected <T> T llamar(String operacion, Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (IntegracionBancariaException e) {
            throw e;
        } catch (RestClientResponseException e) {
            throw traducirEstado(operacion, e.getStatusCode().value(), e);
        } catch (ResourceAccessException e) {
            throw new BancoNoDisponibleException(banco(), operacion + ": el banco no respondió a tiempo", e);
        } catch (RestClientException e) {
            throw new RespuestaBancoInvalidaException(banco(), operacion + ": no se pudo leer la respuesta", e);
        }
    }

    private IntegracionBancariaException traducirEstado(String operacion, int estado, Exception causa) {
        if (estado == 401 || estado == 403) {
            return new CredencialesBancoRechazadasException(banco(),
                    operacion + ": el banco rechazó las credenciales (HTTP " + estado + ")");
        }
        if (estado == 404) {
            return new CuentaNoEncontradaEnBancoException(banco(), operacion + ": la cuenta no existe en el banco");
        }
        if (estado == 429 || estado >= 500) {
            return new BancoNoDisponibleException(banco(), operacion + ": el banco respondió HTTP " + estado, causa);
        }
        return new RespuestaBancoInvalidaException(banco(), operacion + ": respuesta HTTP " + estado + " inesperada", causa);
    }

    protected RespuestaBancoInvalidaException respuestaInvalida(String detalle, Throwable causa) {
        return new RespuestaBancoInvalidaException(banco(), detalle, causa);
    }
}
