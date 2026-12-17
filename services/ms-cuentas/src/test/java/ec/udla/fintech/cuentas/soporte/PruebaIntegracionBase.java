package ec.udla.fintech.cuentas.soporte;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.lifecycle.Startables;

/**
 * Base de las pruebas de integración: PostgreSQL 17, Redis 7.4 y RabbitMQ 4.1 reales (Testcontainers) y
 * los tres bancos simulados con los mismos mappings de docker-compose. Los contenedores se inician una
 * sola vez y todas las clases comparten el mismo contexto de Spring.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class PruebaIntegracionBase {

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    protected static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine")
            .withCommand("redis-server", "--requirepass", "redis_dev")
            .withExposedPorts(6379);
    protected static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4.1-management-alpine");

    protected static final WireMockServer BANCO_A = BancoSimulado.iniciar("banco-a");
    protected static final WireMockServer BANCO_B = BancoSimulado.iniciar("banco-b");
    protected static final WireMockServer BANCO_C = BancoSimulado.iniciar("banco-c");

    static {
        Startables.deepStart(POSTGRES, REDIS, RABBITMQ).join();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.data.redis.host", REDIS::getHost);
        registro.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registro.add("spring.data.redis.password", () -> "redis_dev");
        registro.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registro.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registro.add("spring.rabbitmq.username", () -> "guest");
        registro.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
        registro.add("bancos.a.url", BANCO_A::baseUrl);
        registro.add("bancos.b.url", BANCO_B::baseUrl);
        registro.add("bancos.c.url", BANCO_C::baseUrl);
        registro.add("bancos.tiempo-lectura", () -> "1s");
        // Tiempos cortos para que las pruebas del Circuit Breaker no esperen 30 segundos
        registro.add("resilience4j.circuitbreaker.configs.default.wait-duration-in-open-state", () -> "2s");
        registro.add("resilience4j.retry.configs.default.wait-duration", () -> "50ms");
    }

    @Autowired
    protected CircuitBreakerRegistry circuitos;

    @BeforeEach
    void reiniciarBancosYCircuitos() {
        for (WireMockServer banco : new WireMockServer[]{BANCO_A, BANCO_B, BANCO_C}) {
            banco.resetToDefaultMappings();
            banco.resetRequests();
        }
        circuitos.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
    }
}
