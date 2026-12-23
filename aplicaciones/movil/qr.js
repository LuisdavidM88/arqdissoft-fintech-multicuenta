// Escribe una página con el código QR que abre la aplicación en Expo Go: node qr.js > qr.html
const QRCode = require('qrcode');

const direccion = `exp://${process.env.REACT_NATIVE_PACKAGER_HOSTNAME}:8088`;
QRCode.toString(direccion, { type: 'svg', margin: 1, color: { dark: '#10363f' } }).then((svg) => {
  console.log(`<!doctype html><html lang="es"><meta charset="utf-8"><title>Multicuenta en el tel&eacute;fono</title>
<body style="margin:0;min-height:100vh;display:grid;place-content:center;justify-items:center;gap:20px;background:#e9efee;color:#10282b;font:20px/1.5 Verdana,sans-serif;text-align:center">
<h1 style="margin:0">Abre Multicuenta en tu tel&eacute;fono</h1>
<div style="width:380px;background:#fff;padding:20px">${svg}</div>
<p style="margin:0;max-width:34em">Con el tel&eacute;fono en la misma red Wi-Fi: en iPhone, apunta con la c&aacute;mara; en Android, usa &laquo;Scan QR code&raquo; dentro de Expo Go.</p>
<p style="margin:0">${direccion}</p></body></html>`);
});
