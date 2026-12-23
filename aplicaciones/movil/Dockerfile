# syntax=docker/dockerfile:1
# Servidor de desarrollo de la aplicación móvil: la entrega a Expo Go en el teléfono. Al construirla se revisa el código
# y se ejecutan las pruebas. Para publicarla en las tiendas se compila con EAS Build; no se despliega como contenedor.

FROM node:22-alpine
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npm run verificar && mkdir -p .expo && chown node:node . .expo tsconfig.json
# Aquí guarda Expo la cuenta con la que se inició sesión; docker-compose la conserva en un volumen
RUN mkdir -p /home/node/.expo && chown node:node /home/node/.expo
USER node
# CI=1: sin preguntas en la consola. REACT_NATIVE_PACKAGER_HOSTNAME es la dirección de la computadora en la red Wi-Fi
ENV CI=1 EXPO_NO_TELEMETRY=1 REACT_NATIVE_PACKAGER_HOSTNAME=localhost
EXPOSE 8088
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=5 \
    CMD wget -qO- http://127.0.0.1:8088/status | grep -q running || exit 1
CMD ["npx", "expo", "start", "--host", "lan", "--port", "8088"]
