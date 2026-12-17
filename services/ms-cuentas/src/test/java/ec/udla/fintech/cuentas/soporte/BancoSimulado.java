package ec.udla.fintech.cuentas.soporte;

import com.github.tomakehurst.wiremock.WireMockServer;
import ec.udla.fintech.cuentas.integracion.PropiedadesBancos;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

/**
 * Levanta en las pruebas los mismos bancos simulados que usa docker-compose: lee los mappings de la
 * carpeta bancos-simulados del repositorio, así las pruebas y el entorno local comparten el contrato.
 */
public final class BancoSimulado {

    private BancoSimulado() {
    }

    public static WireMockServer iniciar(String carpeta) {
        Path directorio = Path.of("..", "..", "bancos-simulados", carpeta).toAbsolutePath().normalize();
        if (!Files.isDirectory(directorio.resolve("mappings"))) {
            throw new IllegalStateException("No se encontraron los mappings en " + directorio);
        }
        WireMockServer servidor = new WireMockServer(options()
                .dynamicPort()
                .usingFilesUnderDirectory(directorio.toString())
                .globalTemplating(true));
        servidor.start();
        return servidor;
    }

    public static PropiedadesBancos propiedades(String urlA, String urlB, String urlC, Duration tiempoLectura) {
        return new PropiedadesBancos(
                Duration.ofSeconds(2),
                tiempoLectura,
                new PropiedadesBancos.BancoA(urlA, "fintech-multicuenta", "secreto-banco-a"),
                new PropiedadesBancos.BancoB(urlB, "clave-banco-b"),
                new PropiedadesBancos.BancoC(urlC, "fintech", "clave-banco-c"));
    }

    public static PropiedadesBancos propiedadesUnBanco(String url) {
        return propiedades(url, url, url, Duration.ofSeconds(1));
    }
}
