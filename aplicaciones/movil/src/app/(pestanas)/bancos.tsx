import { useMutation } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { useRouter } from 'expo-router';
import { StyleSheet, View } from 'react-native';
import { otorgar } from '../../api/conectarBanco';
import { useConsentimientos, useCuentas, useDesvincular, useRefrescarBancos, useRetirarPermiso } from '../../api/consultas';
import type { BancoId, Consentimiento, Cuenta, Finalidad } from '../../api/tipos';
import { mensajeDe, useAvisar } from '../../componentes/avisos';
import { Boton, Enlace, Hoja, Texto, Titulo } from '../../componentes/basicos';
import { confirmar } from '../../componentes/confirmar';
import { Consulta } from '../../componentes/Consulta';
import { Pantalla } from '../../componentes/Pantalla';
import { COLOR, COLOR_BANCO } from '../../tema';
import { BANCOS, dolares, fecha, FINALIDADES, hoy, NOMBRE_BANCO, nombreCuenta, ORDEN_FINALIDADES, sumarMeses, terminadaEn } from '../../textos';

export default function Bancos() {
  const router = useRouter();
  const consentimientos = useConsentimientos();
  const cuentas = useCuentas();
  return (
    <Pantalla>
      <Texto suave>Cada permiso es para un banco y un solo uso, y vence solo. Puedes retirarlo cuando quieras.</Texto>
      <Boton onPress={() => router.push('/conectar')}>Conectar un banco</Boton>
      <Consulta consulta={consentimientos} que="tus permisos">
        {(lista) => {
          const vigentes = lista.filter((c) => c.estado === 'VIGENTE');
          const suyas = (b: BancoId) => cuentas.data?.cuentas.filter((c) => c.bancoId === b) ?? [];
          const conectados = BANCOS.filter((b) => vigentes.some((c) => c.bancoId === b) || suyas(b).length > 0);
          return conectados.length === 0
            ? <Hoja><Texto suave>No hay ningún banco conectado.</Texto></Hoja>
            : conectados.map((b) => <UnBanco key={b} banco={b} permisos={vigentes.filter((c) => c.bancoId === b)} cuentas={suyas(b)} />);
        }}
      </Consulta>
    </Pantalla>
  );
}

function UnBanco({ banco, permisos, cuentas }: { banco: BancoId; permisos: Consentimiento[]; cuentas: Cuenta[] }) {
  const retirar = useRetirarPermiso();
  const desvincular = useDesvincular();
  const refrescar = useRefrescarBancos();
  const avisar = useAvisar();
  const alFallar = (e: unknown) => avisar(mensajeDe(e), 'error');
  const dar = useMutation({
    mutationFn: (f: Finalidad) => otorgar(banco, f, sumarMeses(hoy(), 12), randomUUID()),
    onSuccess: () => { refrescar(); avisar('Permiso otorgado por 12 meses.'); },
    onError: alFallar,
  });
  const preguntarRetiro = (permiso: Consentimiento) => confirmar({
    titulo: `¿Retirar el permiso del ${NOMBRE_BANCO[banco]}?`,
    texto: `${FINALIDADES[permiso.finalidad].nombre}. ${FINALIDADES[permiso.finalidad].alRetirar}`,
    accion: 'Retirar permiso',
    alConfirmar: () => retirar.mutate(permiso.id, { onSuccess: () => avisar('Permiso retirado. Los datos se están borrando.'), onError: alFallar }),
  });
  const preguntarDesvinculo = (cuenta: Cuenta) => confirmar({
    titulo: '¿Desvincular esta cuenta?',
    texto: `Se borran de la libreta la cuenta ${terminadaEn(cuenta)} y sus movimientos. Los permisos del banco siguen vigentes.`,
    accion: 'Desvincular',
    alConfirmar: () => desvincular.mutate(cuenta.id, { onSuccess: () => avisar('Cuenta desvinculada.'), onError: alFallar }),
  });
  return (
    <Hoja style={[estilos.banco, { borderLeftColor: COLOR_BANCO[banco] }]}>
      <Titulo>{NOMBRE_BANCO[banco]}</Titulo>
      {cuentas.map((c) => (
        <View key={c.id} style={estilos.fila}>
          <View style={estilos.crece}>
            <Texto>{nombreCuenta(c)} <Texto suave chico>{terminadaEn(c)}</Texto></Texto>
            <Texto fuerte>{dolares(c.saldo.monto)}</Texto>
          </View>
          <Enlace etiqueta={`Desvincular ${nombreCuenta(c)} ${terminadaEn(c)}`} ocupado={desvincular.isPending} onPress={() => preguntarDesvinculo(c)}>Desvincular</Enlace>
        </View>
      ))}
      {ORDEN_FINALIDADES.map((f) => {
        const permiso = permisos.find((p) => p.finalidad === f);
        return (
          <View key={f} style={estilos.permiso}>
            <Texto fuerte>{FINALIDADES[f].nombre}</Texto>
            <Texto chico suave>{FINALIDADES[f].explicacion}</Texto>
            <View style={estilos.fila}>
              <Texto chico suave={!permiso} style={[estilos.crece, permiso && estilos.bien]}>{permiso ? `Autorizado hasta el ${fecha(permiso.vigenteHasta)}` : 'Sin permiso'}</Texto>
              {permiso
                ? <Boton clase="claro" ocupado={retirar.isPending} etiqueta={`Retirar permiso: ${FINALIDADES[f].nombre}, ${NOMBRE_BANCO[banco]}`} onPress={() => preguntarRetiro(permiso)}>Retirar</Boton>
                : <Boton clase="claro" ocupado={dar.isPending} etiqueta={`Dar permiso: ${FINALIDADES[f].nombre}, ${NOMBRE_BANCO[banco]}`} onPress={() => dar.mutate(f)}>Dar permiso</Boton>}
            </View>
          </View>
        );
      })}
    </Hoja>
  );
}

const estilos = StyleSheet.create({
  banco: { borderLeftWidth: 8 },
  fila: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  crece: { flex: 1 },
  permiso: { borderTopWidth: 1, borderTopColor: COLOR.renglon, paddingTop: 12, gap: 2 },
  bien: { color: COLOR.bien },
});
