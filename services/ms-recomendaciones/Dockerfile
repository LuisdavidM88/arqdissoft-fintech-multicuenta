# syntax=docker/dockerfile:1
# Imagen del servicio de recomendaciones en dos etapas: se compila con Maven y se ejecuta solo con el JRE.

FROM maven:3.9-eclipse-temurin-21 AS construccion
WORKDIR /fuente
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q package -DskipTests \
    && cp target/ms-recomendaciones-*.jar /fuente/app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S fintech && adduser -S fintech -G fintech
WORKDIR /app
COPY --from=construccion /fuente/app.jar app.jar
USER fintech
EXPOSE 8086
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
    CMD wget -qO- http://localhost:8086/actuator/health/liveness | grep -q UP || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
