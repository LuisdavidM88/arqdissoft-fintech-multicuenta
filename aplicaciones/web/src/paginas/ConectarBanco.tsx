import { useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { conectarBanco, type Paso } from '../api/conectarBanco';
import { useRefrescarBancos } from '../api/consultas';
import type { BancoId, Finalidad } from '../api/tipos';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { BANCOS, CUENTA_DE_PRUEBA, FINALIDADES, NOMBRE_BANCO, ORDEN_FINALIDADES, hoy, sumarMeses } from '../textos';
import { resumen } from './Libreta';

const PASOS: Record<Paso, string> = {
  permisos: 'Registrando tus permisos…', cuenta: 'Vinculando la cuenta…', movimientos: 'Trayendo los movimientos…',
};
const nuevasLlaves = () =>
  Object.fromEntries([...ORDEN_FINALIDADES, 'vincular', 'sincronizar'].map((c) => [c, crypto.randomUUID()]));

export function ConectarBanco() {
  const [banco, setBanco] = useState<BancoId | ''>('');
  const [finalidades, setFinalidades] = useState<Finalidad[]>(['CONSOLIDAR_SALDOS']);
  const [paso, setPaso] = useState<Paso | null>(null);
  const [falla, setFalla] = useState('');
  // La llave cambia solo si cambian los datos: reintentar lo mismo no duplica nada
  const llaves = useRef<{ datos: string; valores: Record<string, string> }>({ datos: '', valores: {} });
  const navegar = useNavigate();
  const avisar = useAvisar();
  const refrescar = useRefrescarBancos();

  const alternar = (f: Finalidad) =>
    setFinalidades((lista) => (lista.includes(f) ? lista.filter((x) => x !== f) : [...lista, f]));

  const enviar = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!banco) return;
    const datos = new FormData(e.currentTarget);
    const conexion = {
      bancoId: banco,
      finalidades: ORDEN_FINALIDADES.filter((f) => finalidades.includes(f)),
      vigenteHasta: sumarMeses(hoy(), Number(datos.get('meses'))),
      numeroCuenta: String(datos.get('numero')).trim(),
      alias: String(datos.get('alias')).trim(),
    };
    const huella = JSON.stringify(conexion);
    if (llaves.current.datos !== huella) {
      llaves.current = { datos: huella, valores: nuevasLlaves() };
    }
    setFalla('');
    try {
      const { sincronizacion } = await conectarBanco({ ...conexion, llaves: llaves.current.valores }, setPaso);
      refrescar();
      avisar(`${NOMBRE_BANCO[banco]} conectado. ${resumen(sincronizacion)}`, sincronizacion.estado === 'COMPLETADA' ? 'bien' : 'error');
      void navegar('/');
    } catch (error) {
      refrescar();
      setFalla(mensajeDe(error));
      setPaso(null);
    }
  };

  return (
    <>
      <p className="volver"><Link to="/bancos">Volver a Bancos</Link></p>
      <h1>Conectar un banco</h1>
      <form className="hoja conectar" onSubmit={(e) => void enviar(e)}>
        <fieldset className="opciones opciones-banco" disabled={paso !== null}>
          <legend>¿Qué banco?</legend>
          {BANCOS.map((b) => (
            <label key={b} className={`opcion ${b.toLowerCase()}`}>
              <input type="radio" name="banco" required checked={banco === b} onChange={() => setBanco(b)} />
              <span><strong>{NOMBRE_BANCO[b]}</strong></span>
            </label>
          ))}
        </fieldset>

        <fieldset className="opciones" disabled={paso !== null}>
          <legend>¿Para qué podemos usar sus datos?</legend>
          {ORDEN_FINALIDADES.map((f) => {
            const necesaria = f === 'CONSOLIDAR_SALDOS';
            return (
              <label key={f} className="opcion">
                <input type="checkbox" checked={finalidades.includes(f)} disabled={necesaria} onChange={() => alternar(f)} />
                <span>
                  <strong>{FINALIDADES[f].nombre}</strong>
                  <small>{FINALIDADES[f].explicacion}{necesaria && ' Hace falta para conectar la cuenta.'}</small>
                </span>
              </label>
            );
          })}
          <label>Durante
            <select name="meses" defaultValue="12"><option value="3">3 meses</option><option value="6">6 meses</option><option value="12">12 meses</option></select>
          </label>
        </fieldset>

        <fieldset disabled={paso !== null}>
          <legend>¿Qué cuenta?</legend>
          <div className="en-fila">
            <label>Número de cuenta
              <input name="numero" required inputMode="numeric" autoComplete="off" pattern="[0-9]{10,20}" title="Entre 10 y 20 números, sin espacios" aria-describedby="ayuda-numero" />
            </label>
            <label>Nombre para reconocerla (opcional)<input name="alias" maxLength={40} autoComplete="off" /></label>
          </div>
          <p id="ayuda-numero" className="ayuda">
            Se guarda cifrado y solo verás los últimos 4 números.
            {banco && <> El {NOMBRE_BANCO[banco]} es simulado; su cuenta de prueba es {CUENTA_DE_PRUEBA[banco]}.</>}
          </p>
          <label className="opcion">
            <input type="checkbox" required />
            <span>Autorizo a consultar mis datos de este banco solo para lo que marqué. Puedo retirar el permiso cuando quiera.</span>
          </label>
        </fieldset>

        {falla && <p className="falla" role="alert"><strong>No se pudo conectar.</strong> {falla} Al intentar otra vez se continúa donde quedó.</p>}
        <div className="acciones">
          <button type="submit" className="boton" disabled={paso !== null}>Conectar banco</button>
          <span role="status">{paso && PASOS[paso]}</span>
        </div>
      </form>
    </>
  );
}
