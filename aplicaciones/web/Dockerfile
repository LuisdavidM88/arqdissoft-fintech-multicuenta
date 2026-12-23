# syntax=docker/dockerfile:1
# Imagen de la aplicación web en dos etapas: se prueba y compila con Node, y se sirve con nginx sin privilegios.

FROM node:22-alpine AS construccion
WORKDIR /fuente
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npm run verificar

FROM nginxinc/nginx-unprivileged:1.29-alpine
ENV URL_API=http://localhost:8080
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --chmod=755 nginx/40-configuracion.sh /docker-entrypoint.d/40-configuracion.sh
COPY --from=construccion --chown=101:101 /fuente/dist /usr/share/nginx/html
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=5 \
    CMD wget -qO- http://127.0.0.1:8080/salud | grep -q ok || exit 1
