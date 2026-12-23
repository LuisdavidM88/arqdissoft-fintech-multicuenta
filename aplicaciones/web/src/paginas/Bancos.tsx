import { useState } from 'react';
import { Link } from 'react-router';
import { useMutation } from '@tanstack/react-query';
import { otorgar } from '../api/conectarBanco';
import { useConsentimientos, useCuentas, useDesvincular, useRefrescarBancos, useRetirarPermiso } from '../api/consultas';
import type { BancoId, Consentimiento, Cuenta, Finalidad } from '../api/tipos';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { Consulta } from '../componentes/Consulta';
import { Confirmar } from '../componentes/Dialogo';
import {
  BANCOS, FINALIDADES, NOMBRE_BANCO, ORDEN_FINALIDADES, dolares, fecha, hoy, nombreCuenta, sumarMeses,
} from '../textos';

export function Bancos() {
  const consentimientos = useConsentimientos();
  const cuentas = useCuentas();
  return (
    <>
      <div className="titulo-y-enlace">
        <h1>Bancos y permisos</h1>
        <Link className="boton" to="/bancos/conectar">Conectar un banco</Link>
      </div>
      <p className="entradilla">Cada permiso es para un banco y un solo uso, y vence solo. Puedes retirarlo cuando quieras.</p>
      <Consulta consulta={consentimientos} que="tus permisos">
        {(lista) => {
          const vigentes = lista.filter((c) => c.estado === 'VIGENTE');
          const conectados = BANCOS.filter((b) => vigentes.some((c) => c.bancoId === b)
            || cuentas.data?.cuentas.some((c) => c.bancoId === b));
          const anteriores = lista.filter((c) => c.estado !== 'VIGENTE');
          return (
            <>
              {conectados.length === 0 && <p className="hoja vacio">No hay ningún banco conectado.</p>}
              {conectados.map((b) => (
                <UnBanco key={b} banco={b} permisos={vigentes.filter((c) => c.bancoId === b)}
                  cuentas={cuentas.data?.cuentas.filter((c) => c.bancoId === b) ?? []} />
              ))}
              {anteriores.length > 0 && (
                <details className="anteriores">
                  <summary>Permisos anteriores ({anteriores.length})</summary>
                  <ul>
                    {anteriores.map((c) => (
                      <li key={c.id}>
                        {NOMBRE_BANCO[c.bancoId]}: {FINALIDADES[c.finalidad].nombre.toLowerCase()}.{' '}
                        {c.estado === 'REVOCADO' && c.revocadoEn ? `Retirado el ${fecha(c.revocadoEn)}.` : `Venció el ${fecha(c.vigenteHasta)}.`}
                      </li>
                    ))}
                  </ul>
                </details>
              )}
            </>
          );
        }}
      </Consulta>
    </>
  );
}

function UnBanco({ banco, permisos, cuentas }: { banco: BancoId; permisos: Consentimiento[]; cuentas: Cuenta[] }) {
  const [retirar, setRetirar] = useState<Consentimiento | null>(null);
  const [quitar, setQuitar] = useState<Cuenta | null>(null);
  const retirarPermiso = useRetirarPermiso();
  const desvincular = useDesvincular();
  const refrescar = useRefrescarBancos();
  const avisar = useAvisar();
  const dar = useMutation({
    mutationFn: (f: Finalidad) => otorgar(banco, f, sumarMeses(hoy(), 12), crypto.randomUUID()),
    onSuccess: () => { refrescar(); avisar('Permiso otorgado por 12 meses.'); },
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <section className={`hoja un-banco ${banco.toLowerCase()}`} aria-labelledby={`titulo-${banco}`}>
      <h2 id={`titulo-${banco}`}>{NOMBRE_BANCO[banco]}</h2>
      <ul className="cuentas">
        {cuentas.map((c) => (
          <li key={c.id}>
            <span className="cuenta-datos">{nombreCuenta(c)} <span className="numero-cuenta">{c.numeroEnmascarado.replace(/\*+/, 'terminada en ')}</span></span>
            <span className="cuenta-saldo">{dolares(c.saldo.monto)}</span>
            <button type="button" className="enlace" onClick={() => setQuitar(c)}>Desvincular</button>
          </li>
        ))}
      </ul>
      <ul className="permisos">
        {ORDEN_FINALIDADES.map((f) => {
          const permiso = permisos.find((p) => p.finalidad === f);
          return (
            <li key={f}>
              <div>
                <strong>{FINALIDADES[f].nombre}</strong>
                <small>{FINALIDADES[f].explicacion}</small>
                <small className={permiso ? 'permiso-si' : 'permiso-no'}>{permiso ? `Autorizado hasta el ${fecha(permiso.vigenteHasta)}` : 'Sin permiso'}</small>
              </div>
              {permiso
                ? <button type="button" className="boton boton-claro" aria-label={`Retirar permiso: ${FINALIDADES[f].nombre}, ${NOMBRE_BANCO[banco]}`} onClick={() => setRetirar(permiso)}>Retirar</button>
                : <button type="button" className="boton boton-claro" aria-label={`Dar permiso: ${FINALIDADES[f].nombre}, ${NOMBRE_BANCO[banco]}`} disabled={dar.isPending} onClick={() => dar.mutate(f)}>Dar permiso</button>}
            </li>
          );
        })}
      </ul>
      {retirar && (
        <Confirmar titulo={`¿Retirar el permiso del ${NOMBRE_BANCO[banco]}?`} accion="Retirar permiso" ocupado={retirarPermiso.isPending}
          alCerrar={() => setRetirar(null)}
          alConfirmar={() => retirarPermiso.mutate(retirar.id, {
            onSuccess: () => { setRetirar(null); avisar('Permiso retirado. Los datos se están borrando.'); },
            onError: (e) => { setRetirar(null); avisar(mensajeDe(e), 'error'); },
          })}>
          <p><strong>{FINALIDADES[retirar.finalidad].nombre}.</strong> {FINALIDADES[retirar.finalidad].alRetirar}</p>
          <p>El borrado queda en tu registro de accesos, en Mis datos.</p>
        </Confirmar>
      )}
      {quitar && (
        <Confirmar titulo="¿Desvincular esta cuenta?" accion="Desvincular" ocupado={desvincular.isPending} alCerrar={() => setQuitar(null)}
          alConfirmar={() => desvincular.mutate(quitar.id, {
            onSuccess: () => { setQuitar(null); avisar('Cuenta desvinculada.'); },
            onError: (e) => { setQuitar(null); avisar(mensajeDe(e), 'error'); },
          })}>
          <p>Se borran de la libreta la cuenta {quitar.numeroEnmascarado.replace(/\*+/, 'terminada en ')} y sus movimientos. Los permisos del banco siguen vigentes.</p>
        </Confirmar>
      )}
    </section>
  );
}
