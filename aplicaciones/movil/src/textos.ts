import type { BancoId, Cuenta, Finalidad, Movimiento, Regla, RegistroAuditoria, Sincronizacion, Solicitud, TipoRegla } from './api/tipos';

export const BANCOS: BancoId[] = ['BANCO_A', 'BANCO_B', 'BANCO_C'];
export const NOMBRE_BANCO: Record<BancoId, string> = { BANCO_A: 'Banco A', BANCO_B: 'Banco B', BANCO_C: 'Banco C' };
/** Los tres bancos son simulados; estas son sus cuentas de prueba. */
export const CUENTA_DE_PRUEBA: Record<BancoId, string> = {
  BANCO_A: '2200456789', BANCO_B: '0457812390', BANCO_C: '7788001122',
};

export const FINALIDADES: Record<Finalidad, { nombre: string; explicacion: string; alRetirar: string }> = {
  CONSOLIDAR_SALDOS: {
    nombre: 'Ver saldos y movimientos',
    explicacion: 'Consulta tu saldo y tus movimientos para mostrarlos en la libreta.',
    alRetirar: 'Se desvinculan tus cuentas de este banco y se borran sus movimientos.',
  },
  RECOMENDAR_AHORRO: {
    nombre: 'Recomendarte cómo ahorrar',
    explicacion: 'Analiza tus gastos para buscar pagos repetidos y calcular cuánto podrías guardar.',
    alRetirar: 'Se borran los gastos y las recomendaciones que salieron de este banco.',
  },
  DETECTAR_MOVIMIENTOS_INUSUALES: {
    nombre: 'Avisarte de movimientos inusuales',
    explicacion: 'Compara cada débito con tus gastos habituales y te avisa si algo no cuadra.',
    alRetirar: 'Dejas de recibir avisos de este banco y se borran sus alertas.',
  },
};
export const ORDEN_FINALIDADES = Object.keys(FINALIDADES) as Finalidad[];

export const CATEGORIAS: Record<string, string> = {
  INGRESO: 'Ingresos', ALIMENTACION: 'Alimentación', RESTAURANTES: 'Restaurantes', SUSCRIPCIONES: 'Suscripciones',
  TRANSPORTE: 'Transporte', SERVICIOS_BASICOS: 'Servicios básicos', SALUD: 'Salud', HOGAR: 'Hogar',
  ENTRETENIMIENTO: 'Entretenimiento', BIENESTAR: 'Bienestar', EFECTIVO: 'Retiros en efectivo', DEUDAS: 'Deudas',
  COMPRAS: 'Compras', OTROS: 'Otros',
};

const TIPO_CUENTA: Record<string, string> = { AHORROS: 'Ahorros', CORRIENTE: 'Corriente', TARJETA_CREDITO: 'Tarjeta de crédito' };
/** El banco C no informa el tipo de cuenta en su extracto. */
export const nombreCuenta = (c: Pick<Cuenta, 'alias' | 'tipo'>) => c.alias || TIPO_CUENTA[c.tipo] || 'Cuenta';

export const REGLAS: Record<TipoRegla, { nombre: string; explicacion: string }> = {
  MONTO_MAXIMO: { nombre: 'Montos altos', explicacion: 'Avisa cuando un débito pasa del monto que elijas.' },
  HORARIO: { nombre: 'Horario', explicacion: 'Avisa de los débitos entre dos horas, por ejemplo de noche.' },
  COMERCIO_NUEVO: { nombre: 'Comercio nuevo', explicacion: 'Avisa la primera vez que pagas en un comercio que no has reconocido.' },
};

export const ESTADO_SOLICITUD: Record<Solicitud['estado'], string> = {
  RECIBIDA: 'Recibida', EN_REVISION: 'En revisión', ATENDIDA: 'Atendida', RECHAZADA: 'Rechazada',
};
export const TIPO_SOLICITUD: Record<Solicitud['tipo'], string> = {
  ELIMINACION: 'Eliminar mis datos', OPOSICION: 'Oponerme a un uso',
};

const ACCIONES: Record<RegistroAuditoria['accion'], string> = {
  CONSULTA: 'Consulta de', CREACION: 'Registro de', MODIFICACION: 'Cambio en', REVOCACION: 'Retiro de',
  ELIMINACION: 'Borrado de', EXPORTACION: 'Descarga de',
};

export function quien(actor: string): string {
  if (actor === 'titular') return 'Tú';
  if (actor.startsWith('soporte:')) return 'Analista de soporte';
  if (actor === 'servicio-cuentas') return 'Servicio de cuentas';
  if (actor === 'fn-notificador') return 'Servicio de avisos';
  if (actor === 'sistema') return 'La plataforma';
  return actor;
}

export function queHizo(registro: RegistroAuditoria): string {
  return `${ACCIONES[registro.accion]} ${recurso(registro.recurso)}`.replace(/ de el /, ' del ');
}

function recurso(clave: string): string {
  const [tipo, detalle = ''] = clave.split('/');
  const banco = detalle in NOMBRE_BANCO ? ` del ${NOMBRE_BANCO[detalle as BancoId]}` : '';
  if (tipo === 'consentimiento') return `un permiso${banco}`;
  if (tipo === 'cuentas') return `las cuentas y movimientos${banco}`;
  if (tipo === 'solicitud') return 'una solicitud';
  if (tipo === 'auditoria') return 'este registro';
  if (clave === 'titular/contacto') return 'el correo, para enviar un aviso';
  if (clave === 'titular/datos-personales') return 'los datos de contacto';
  if (clave === 'titular/cuenta-de-acceso') return 'el usuario de inicio de sesión';
  return 'los datos del titular';
}

const MOTIVOS: Record<string, string> = {
  TITULAR: 'Lo pidió el titular', SOLICITUD_ELIMINACION: 'Por la solicitud de eliminación',
  VIGENCIA_TERMINADA: 'Terminó su vigencia',
};

/** El detalle viene en palabras del sistema; aquí se escribe como lo leería el titular. */
export function detalleDe({ finalidad, detalle }: RegistroAuditoria): string {
  const texto = (detalle ?? '')
    .replace(/^Alcance \[(.+)\], vigente hasta (\d{4}-\d{2}-\d{2})$/, (_, alcance: string, hasta: string) =>
      `${alcance === 'MOVIMIENTOS' ? 'Movimientos' : alcance === 'SALDOS' ? 'Saldos' : 'Saldos y movimientos'}, hasta el ${fecha(hasta)}`)
    .replace(/^Estado: (\w+)$/, (_, estado: Solicitud['estado']) => `Estado: ${(ESTADO_SOLICITUD[estado] ?? estado).toLowerCase()}`)
    .replace(/^Campos: /, 'Cambió: ').replace('telefono', 'teléfono')
    .replace(/^Motivo: (\w+)$/, (_, motivo: string) => MOTIVOS[motivo] ?? '');
  const uso = finalidad ? FINALIDADES[finalidad].nombre : '';
  return [uso, texto].filter(Boolean).join('. ');
}

const ZONA = 'America/Guayaquil';
const dia = new Intl.DateTimeFormat('es-EC', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: ZONA });
const diaCorto = new Intl.DateTimeFormat('es-EC', { day: 'numeric', month: 'short', timeZone: ZONA });
const diaYHora = new Intl.DateTimeFormat('es-EC', {
  day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false, timeZone: ZONA,
});
const hora = new Intl.DateTimeFormat('es-EC', { hour: '2-digit', minute: '2-digit', hour12: false, timeZone: ZONA });
const numero = new Intl.NumberFormat('es-EC', { minimumFractionDigits: 2, maximumFractionDigits: 2, useGrouping: true });

/** Las fechas sin hora (AAAA-MM-DD) se leen como ese día en Ecuador, no en UTC. */
const leer = (iso: string) => new Date(iso.length === 10 ? `${iso}T12:00:00-05:00` : iso);
export const fecha = (iso: string) => dia.format(leer(iso));
export const fechaCorta = (iso: string) => diaCorto.format(leer(iso)).replace('.', '');
export const fechaYHora = (iso: string) => diaYHora.format(leer(iso)).replace('.', '');
export const soloHora = (iso: string) => hora.format(leer(iso));

export const monto = (valor: number) => numero.format(valor);
export const dolares = (valor: number) => (valor < 0 ? '−$' : '$') + numero.format(Math.abs(valor));

/** Día de hoy en Ecuador, AAAA-MM-DD. */
export const hoy = (ahora = new Date()) => new Intl.DateTimeFormat('en-CA', { timeZone: ZONA }).format(ahora);

export function sumarMeses(iso: string, meses: number): string {
  const [a, m, d] = iso.split('-').map(Number);
  const ultimo = new Date(Date.UTC(a, m - 1 + meses + 1, 0)).getUTCDate();
  return new Date(Date.UTC(a, m - 1 + meses, Math.min(d, ultimo))).toISOString().slice(0, 10);
}

export function sumarDias(iso: string, dias: number): string {
  const [a, m, d] = iso.split('-').map(Number);
  return new Date(Date.UTC(a, m - 1, d + dias)).toISOString().slice(0, 10);
}

const nombreMes = new Intl.DateTimeFormat('es-EC', { month: 'long', year: 'numeric', timeZone: 'UTC' });
export const mesLargo = (mes: string) => nombreMes.format(new Date(`${mes}-15T00:00:00Z`));

export const concepto = (m: Pick<Movimiento, 'comercio' | 'descripcion'>) => m.comercio || m.descripcion;

/** Los servicios escriben «360,00 USD» en sus textos; aquí se lee igual que en el resto de la aplicación: $360,00. */
export const conSigno = (texto: string) => texto.replace(/(\d[\d.]*,\d{2}) USD/g, '$$$1');

/** Una alerta puede tener varias señales; la primera es la principal. */
export const senales = (motivo: string) => conSigno(motivo).split('; ');

export const terminadaEn = (c: Pick<Cuenta, 'numeroEnmascarado'>) => c.numeroEnmascarado.replace(/\*+/, 'terminada en ');

export function resumen(s: Sincronizacion): string {
  const nuevos = s.bancos.reduce((suma, b) => suma + b.movimientosNuevos, 0);
  const cuantos = nuevos === 0 ? 'No hay movimientos nuevos' : nuevos === 1 ? '1 movimiento nuevo' : `${nuevos} movimientos nuevos`;
  const caidos = s.bancos.filter((b) => b.estado === 'BANCO_NO_DISPONIBLE').map((b) => NOMBRE_BANCO[b.bancoId]);
  return caidos.length ? `${cuantos}. No respondió: ${caidos.join(', ')}. Intenta más tarde.` : `${cuantos}.`;
}

export function describirRegla(r: Regla): string {
  if (r.tipo === 'MONTO_MAXIMO') return `Débitos de más de ${dolares(r.montoMaximo ?? 0)}`;
  if (r.tipo === 'HORARIO') return `Débitos entre las ${r.horaDesde?.slice(0, 5)} y las ${r.horaHasta?.slice(0, 5)}`;
  return 'Pagos en un comercio nuevo';
}

export const canalesDe = (r: Regla) => r.canales.map((c) => (c === 'push' ? 'notificación' : 'correo')).join(' y ');
