import { ErrorApi, pedir } from './cliente';
import type { Alcance, BancoId, Consentimiento, Cuenta, Finalidad, Sincronizacion } from './tipos';

/** Cada finalidad pide solo los datos que necesita (minimización). */
export const ALCANCE_DE: Record<Finalidad, Alcance[]> = {
  CONSOLIDAR_SALDOS: ['SALDOS', 'MOVIMIENTOS'],
  RECOMENDAR_AHORRO: ['MOVIMIENTOS'],
  DETECTAR_MOVIMIENTOS_INUSUALES: ['MOVIMIENTOS'],
};

export function otorgar(bancoId: BancoId, finalidad: Finalidad, vigenteHasta: string, llave: string) {
  return pedir<Consentimiento>('/v1/consentimientos', {
    metodo: 'POST',
    cuerpo: { bancoId, finalidad, alcance: ALCANCE_DE[finalidad], vigenteHasta, aceptaTerminos: true },
    llave,
  });
}

export interface Conexion {
  bancoId: BancoId;
  finalidades: Finalidad[];
  vigenteHasta: string;
  numeroCuenta: string;
  alias?: string;
  /** Una llave por operación, estable aunque el usuario vuelva a intentar. */
  llaves: Record<string, string>;
}

export type Paso = 'permisos' | 'cuenta' | 'movimientos';

const ESPERA_MS = 800;
const INTENTOS = 12;

/**
 * Registra los permisos, vincula la cuenta y trae sus movimientos. El servicio de cuentas se entera de los permisos por
 * un evento, así que durante un momento puede responder SIN_CONSENTIMIENTO: se espera y se repite.
 */
export async function conectarBanco(conexion: Conexion, avisar: (paso: Paso) => void, esperaMs = ESPERA_MS) {
  avisar('permisos');
  for (const finalidad of conexion.finalidades) {
    try {
      await otorgar(conexion.bancoId, finalidad, conexion.vigenteHasta, conexion.llaves[finalidad]);
    } catch (error) {
      if (!(error instanceof ErrorApi && error.codigo === 'CONSENTIMIENTO_YA_VIGENTE')) {
        throw error;
      }
    }
  }
  avisar('cuenta');
  const cuenta = await vincular(conexion, esperaMs);
  avisar('movimientos');
  const sincronizacion = await pedir<Sincronizacion>('/v1/sincronizaciones', {
    metodo: 'POST',
    cuerpo: { bancos: [conexion.bancoId] },
    llave: conexion.llaves.sincronizar,
  });
  return { cuenta, sincronizacion };
}

async function vincular(conexion: Conexion, esperaMs: number): Promise<Cuenta> {
  for (let intento = 1; ; intento++) {
    try {
      return await pedir<Cuenta>('/v1/cuentas', {
        metodo: 'POST',
        cuerpo: { bancoId: conexion.bancoId, numeroCuenta: conexion.numeroCuenta, alias: conexion.alias || undefined },
        llave: conexion.llaves.vincular,
      });
    } catch (error) {
      if (!(error instanceof ErrorApi && error.codigo === 'SIN_CONSENTIMIENTO') || intento >= INTENTOS) {
        throw error;
      }
      await new Promise((seguir) => window.setTimeout(seguir, esperaMs));
    }
  }
}
