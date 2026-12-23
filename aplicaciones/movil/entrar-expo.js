// Permite iniciar sesión en Expo con el navegador de la computadora aunque Expo esté dentro de Docker. Al terminar, el
// navegador vuelve a un puerto que Expo elige al azar y que el contenedor no publica: aquí se fija en el 8089.
// Lo usa herramientas/abrir-movil.ps1 con NODE_OPTIONS="--require /app/entrar-expo.js".
const { Server } = require('node:net');

const escuchar = Server.prototype.listen;
Server.prototype.listen = function (puerto, direccion, ...resto) {
  return puerto === 0 && direccion === 'localhost'
    ? escuchar.call(this, 8089, '0.0.0.0', ...resto)
    : escuchar.call(this, puerto, direccion, ...resto);
};
