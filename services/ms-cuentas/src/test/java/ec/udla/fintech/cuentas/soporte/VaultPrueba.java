package ec.udla.fintech.cuentas.soporte;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Vault real para las pruebas, configurado por el mismo script de docker-compose (infra/vault). Está en su propia
 * clase porque el contenedor arranca en otro hilo mientras PruebaIntegracionBase aún se inicializa: una lambda
 * definida allí esperaría a esa clase y la clase al contenedor.
 */
final class VaultPrueba {

    private VaultPrueba() {
    }

    static GenericContainer<?> crear() {
        return new GenericContainer<>("hashicorp/vault:1.20")
                .withCreateContainerCmdModifier(c -> c.withEntrypoint("/bin/sh", "/vault/arranque/iniciar.sh"))
                .withCopyFileToContainer(
                        MountableFile.forHostPath(Path.of("../../infra/vault").toAbsolutePath().normalize()),
                        "/vault/arranque")
                .withEnv("CUENTAS_VAULT_ROLE_ID", "ms-cuentas")
                .withEnv("CUENTAS_VAULT_SECRET_ID", "vault_cuentas_dev")
                .withExposedPorts(8200)
                .waitingFor(Wait.forLogMessage(".*Vault listo.*", 1))
                .withStartupTimeout(Duration.ofSeconds(60));
    }
}
