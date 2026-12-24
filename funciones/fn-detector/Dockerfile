# syntax=docker/dockerfile:1
# Imagen de la función detectora: se compila con Maven y se ejecuta solo con el JRE. La misma imagen sirve en Docker,
# donde la activa RabbitMQ, y en AWS Lambda, donde la activa la Runtime API (EjecucionLambda.java).

FROM maven:3.9-eclipse-temurin-21 AS construccion
WORKDIR /fuente
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q package -DskipTests \
    && cp target/fn-detector-*.jar /fuente/app.jar

FROM eclipse-temurin:21-jre-alpine AS funcion
RUN addgroup -S fintech && adduser -S fintech -G fintech
WORKDIR /app
COPY --from=construccion /fuente/app.jar app.jar
USER fintech
EXPOSE 8084
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
    CMD wget -qO- http://localhost:8084/actuator/health/liveness | grep -q UP || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

# Emulador oficial de AWS Lambda, para invocar la función como lo hace la nube: docker compose --profile lambda up
FROM funcion AS emulador
ADD --chmod=755 --checksum=sha256:3a3494331c212c14366c1073fdc4f0078f58a927da64479413879b0d84e21f20 \
    https://github.com/aws/aws-lambda-runtime-interface-emulator/releases/download/v1.35/aws-lambda-rie /usr/local/bin/aws-lambda-rie
HEALTHCHECK NONE
EXPOSE 8080
ENTRYPOINT ["/usr/local/bin/aws-lambda-rie", "/bin/sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

# Última etapa, la que se publica: la función sin el emulador
FROM funcion
