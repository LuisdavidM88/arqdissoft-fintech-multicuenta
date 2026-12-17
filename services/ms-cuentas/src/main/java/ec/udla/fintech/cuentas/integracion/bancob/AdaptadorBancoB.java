package ec.udla.fintech.cuentas.integracion.bancob;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.CredencialesBancoRechazadasException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.IntegracionBancariaException;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.integracion.AdaptadorBancoHttp;
import ec.udla.fintech.cuentas.integracion.PropiedadesBancos;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Element;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;

import static ec.udla.fintech.cuentas.integracion.FormatosBancarios.decimalLatino;

/**
 * Banco B: servicio XML protegido con una clave de API en la cabecera X-Api-Key. Usa decimales con coma,
 * fechas dd/MM/yyyy sin zona horaria y comunica algunos errores con HTTP 200 y un elemento &lt;Error&gt;.
 */
@Component
public class AdaptadorBancoB extends AdaptadorBancoHttp {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String CABECERA_CLAVE = "X-Api-Key";

    private final RestClient cliente;
    private final PropiedadesBancos.BancoB configuracion;

    public AdaptadorBancoB(PropiedadesBancos propiedades, RestClient.Builder builder) {
        this.configuracion = propiedades.b();
        this.cliente = crearCliente(builder, configuracion.url(), propiedades);
    }

    @Override
    public BancoId banco() {
        return BancoId.BANCO_B;
    }

    @Override
    public SaldoBancario consultarSaldo(String numeroCuenta) {
        return consultar("Consulta de saldo", "/bancob/servicios/saldo", numeroCuenta, "ConsultaSaldoRespuesta", raiz -> {
            Element cuenta = LectorXmlSeguro.hijo(raiz, "Cuenta");
            return new SaldoBancario(
                    BancoId.BANCO_B,
                    TipoCuenta.desdeBanco(cuenta.getAttribute("tipo")),
                    dinero(LectorXmlSeguro.hijo(raiz, "SaldoDisponible")),
                    dinero(LectorXmlSeguro.hijo(raiz, "SaldoContable")),
                    fecha(LectorXmlSeguro.texto(raiz, "FechaCorte")));
        });
    }

    @Override
    public List<MovimientoBancario> consultarMovimientos(String numeroCuenta) {
        return consultar("Consulta de movimientos", "/bancob/servicios/movimientos", numeroCuenta,
                "ConsultaMovimientosRespuesta", raiz -> {
                    Element contenedor = LectorXmlSeguro.hijo(raiz, "Movimientos");
                    return LectorXmlSeguro.hijosDirectos(contenedor, "Movimiento").stream()
                            .map(this::traducir)
                            .toList();
                });
    }

    private <T> T consultar(String operacion, String ruta, String numeroCuenta, String raizEsperada,
                            Function<Element, T> traductor) {
        String xml = llamar(operacion, () -> cliente.get()
                .uri(uri -> uri.path(ruta).queryParam("cuenta", numeroCuenta).build())
                .header(CABECERA_CLAVE, configuracion.apiKey())
                .retrieve()
                .body(String.class));
        if (xml == null || xml.isBlank()) {
            throw respuestaInvalida(operacion + ": el banco B respondió vacío", null);
        }
        try {
            Element raiz = LectorXmlSeguro.leerRaiz(xml);
            if ("Error".equals(raiz.getTagName())) {
                throw errorDeNegocio(operacion, raiz);
            }
            if (!raizEsperada.equals(raiz.getTagName())) {
                throw respuestaInvalida(operacion + ": se esperaba <" + raizEsperada + "> y llegó <" + raiz.getTagName() + ">", null);
            }
            return traductor.apply(raiz);
        } catch (IntegracionBancariaException e) {
            throw e;
        } catch (Exception e) {
            throw respuestaInvalida(operacion + ": XML del banco B no válido (" + e.getMessage() + ")", e);
        }
    }

    private IntegracionBancariaException errorDeNegocio(String operacion, Element error) {
        String codigo = LectorXmlSeguro.texto(error, "Codigo");
        String mensaje = LectorXmlSeguro.texto(error, "Mensaje");
        return switch (codigo) {
            case "B-404" -> new CuentaNoEncontradaEnBancoException(BancoId.BANCO_B, operacion + ": " + mensaje);
            case "B-401", "B-403" -> new CredencialesBancoRechazadasException(BancoId.BANCO_B, operacion + ": " + mensaje);
            default -> respuestaInvalida(operacion + ": error " + codigo + " del banco B (" + mensaje + ")", null);
        };
    }

    private MovimientoBancario traducir(Element movimiento) {
        String tipo = LectorXmlSeguro.texto(movimiento, "Tipo");
        TipoMovimiento tipoMovimiento = switch (tipo) {
            case "D" -> TipoMovimiento.DEBITO;
            case "C" -> TipoMovimiento.CREDITO;
            default -> throw new IllegalArgumentException("Tipo de movimiento desconocido: " + tipo);
        };
        return new MovimientoBancario(
                LectorXmlSeguro.texto(movimiento, "Referencia"),
                BancoId.BANCO_B,
                fecha(LectorXmlSeguro.texto(movimiento, "Fecha")),
                tipoMovimiento,
                dinero(LectorXmlSeguro.hijo(movimiento, "Valor")),
                LectorXmlSeguro.texto(movimiento, "Detalle"),
                null);
    }

    private static Dinero dinero(Element valor) {
        String moneda = valor.getAttribute("moneda");
        return new Dinero(decimalLatino(valor.getTextContent()), moneda.isBlank() ? "USD" : moneda);
    }

    private static Instant fecha(String texto) {
        return LocalDateTime.parse(texto, FORMATO_FECHA).atZone(ZONA_ECUADOR).toInstant();
    }
}
