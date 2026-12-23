import { useState } from 'react';
import { Marca } from '../componentes/Marco';
import { Renglones } from '../componentes/Renglones';
import type { Alerta, Movimiento } from '../api/tipos';
import { crearCuenta, iniciarSesion } from '../sesion/administrador';

const usd = (monto: number) => ({ monto, moneda: 'USD' });
const EJEMPLO = [
  { id: '1', bancoId: 'BANCO_A', fecha: '2026-12-16T15:20:00Z', tipo: 'DEBITO', importe: usd(73.1), comercio: 'Supermercado' },
  { id: '2', bancoId: 'BANCO_C', fecha: '2026-12-15T17:00:00Z', tipo: 'CREDITO', importe: usd(1200), comercio: 'Sueldo' },
  { id: '3', bancoId: 'BANCO_B', fecha: '2026-12-14T07:17:00Z', tipo: 'DEBITO', importe: usd(1850), comercio: 'Compra por Internet' },
  { id: '4', bancoId: 'BANCO_A', fecha: '2026-12-12T20:00:00Z', tipo: 'DEBITO', importe: usd(12.99), comercio: 'Suscripción de video' },
] as Movimiento[];
const ALERTA_EJEMPLO = [{ movimientoId: '3', reconocida: false, motivo: 'es mucho más alto que tus gastos habituales' }] as Alerta[];

export function Entrada({ ruta }: { ruta: string }) {
  const [falla, setFalla] = useState(false);
  const [abriendo, setAbriendo] = useState(false);
  const ir = (accion: () => Promise<void>) => {
    setFalla(false);
    setAbriendo(true);
    accion().catch(() => { setFalla(true); setAbriendo(false); });
  };
  return (
    <div className="entrada">
      <header><Marca /></header>
      <main>
        <section className="entrada-texto">
          <h1>Todos tus bancos en una sola libreta</h1>
          <p>
            Mira juntos los saldos y movimientos de tus cuentas, encuentra pagos repetidos entre bancos y recibe un aviso
            cuando algo no parezca tuyo.
          </p>
          <div className="acciones">
            <button type="button" className="boton" disabled={abriendo} onClick={() => ir(() => iniciarSesion(ruta))}>Iniciar sesión</button>
            <button type="button" className="boton boton-claro" disabled={abriendo} onClick={() => ir(crearCuenta)}>Crear cuenta</button>
          </div>
          {falla && (
            <p className="falla" role="alert">No se pudo abrir el inicio de sesión. Espera unos segundos e intenta otra vez.</p>
          )}
          <p className="entrada-nota">
            Tú decides qué banco conectar y para qué. Puedes retirar cada permiso cuando quieras y tus datos se borran.
          </p>
        </section>
        <figure className="hoja entrada-hoja">
          <Renglones movimientos={EJEMPLO} alertas={ALERTA_EJEMPLO} titulo="Ejemplo de libreta" compacta />
          <figcaption>Ejemplo con datos ficticios. Lo resaltado es un movimiento inusual por revisar.</figcaption>
        </figure>
      </main>
    </div>
  );
}
