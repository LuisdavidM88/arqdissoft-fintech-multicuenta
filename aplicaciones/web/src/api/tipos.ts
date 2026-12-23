import type { components } from './contrato';

/** Tipos del contrato OpenAPI publicado en SwaggerHub; se generan con `npm run tipos`. */
type Esquemas = components['schemas'];

export type BancoId = Esquemas['BancoId'];
export type Dinero = Esquemas['Dinero'];
export type Cuenta = Esquemas['Cuenta'];
export type ResumenCuentas = Esquemas['ResumenCuentas'];
export type Movimiento = Esquemas['Movimiento'];
export type PaginaMovimientos = Esquemas['PaginaMovimientos'];
export type Sincronizacion = Esquemas['Sincronizacion'];
export type Finalidad = Esquemas['Finalidad'];
export type Alcance = Esquemas['Alcance'];
export type Consentimiento = Esquemas['Consentimiento'];
export type DatosTitular = Esquemas['DatosTitular'];
export type EstadoSolicitud = Esquemas['EstadoSolicitud'];
export type Solicitud = Esquemas['Solicitud'];
export type RegistroAuditoria = Esquemas['RegistroAuditoria'];
export type Alerta = Esquemas['Alerta'];
export type Regla = Esquemas['Regla'];
export type ReglaCrear = Esquemas['ReglaCrear'];
export type TipoRegla = Esquemas['TipoRegla'];
export type Recomendacion = Esquemas['Recomendacion'];
export type GastosMes = Esquemas['GastosMes'];
export type CuerpoError = Esquemas['Error'];
