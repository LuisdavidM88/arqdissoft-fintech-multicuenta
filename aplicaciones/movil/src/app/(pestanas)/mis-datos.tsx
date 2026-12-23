import { useRouter } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { descargar } from '../../api/cliente';
import { useAuditoria, useDatosTitular, useRectificar, useSolicitudes } from '../../api/consultas';
import type { DatosTitular } from '../../api/tipos';
import { mensajeDe, useAvisar } from '../../componentes/avisos';
import { Acciones, Boton, Campo, Enlace, Falla, Hoja, Texto, Titulo } from '../../componentes/basicos';
import { compartir } from '../../componentes/compartir';
import { Consulta } from '../../componentes/Consulta';
import { Pantalla } from '../../componentes/Pantalla';
import { useTitular } from '../../sesion/ProveedorSesion';
import { cerrarSesion } from '../../sesion/sesion';
import { COLOR } from '../../tema';
import { detalleDe, ESTADO_SOLICITUD, fecha, fechaYHora, hoy, queHizo, quien, TIPO_SOLICITUD } from '../../textos';

export default function MisDatos() {
  const datos = useDatosTitular();
  const { nombre, correo } = useTitular();
  return (
    <Pantalla>
      <Consulta consulta={datos} que="tus datos">
        {(d) => <Contacto datos={d} sesion={{ nombre, correo }} />}
      </Consulta>
      <Descargas />
      <Solicitudes />
      <Registro />
      <Boton clase="claro" onPress={() => void cerrarSesion()}>Cerrar sesión</Boton>
    </Pantalla>
  );
}

function Contacto({ datos, sesion }: { datos: DatosTitular; sesion: { nombre: string; correo: string } }) {
  const rectificar = useRectificar();
  const avisar = useAvisar();
  const [nombre, setNombre] = useState(datos.nombre ?? sesion.nombre);
  const [correo, setCorreo] = useState(datos.correo ?? sesion.correo);
  const [telefono, setTelefono] = useState(datos.telefono ?? '');
  const [falla, setFalla] = useState('');
  const guardar = () => {
    if (telefono.trim() && !/^\+?[0-9]{9,15}$/.test(telefono.trim())) {
      setFalla('El teléfono debe tener entre 9 y 15 números; puede empezar con +.');
      return;
    }
    // Solo se envía lo que cambió: cada cambio queda en el registro del titular
    const cambio = Object.fromEntries(Object.entries({ nombre, correo, telefono })
      .map(([campo, valor]) => [campo, valor.trim()] as const)
      .filter(([campo, valor]) => valor && valor !== (datos[campo as 'nombre' | 'correo' | 'telefono'] ?? '')));
    if (!Object.keys(cambio).length) {
      setFalla('No cambiaste ningún dato.');
      return;
    }
    setFalla('');
    rectificar.mutate(cambio, { onSuccess: () => avisar('Datos guardados.'), onError: (e) => setFalla(mensajeDe(e)) });
  };
  return (
    <Hoja>
      <Titulo>Contacto</Titulo>
      <Texto suave>A este correo llegan los avisos de movimientos inusuales. El correo con el que inicias sesión no cambia.</Texto>
      <Campo etiqueta="Nombre" value={nombre} onChangeText={setNombre} maxLength={80} autoComplete="name" />
      <Campo etiqueta="Correo" value={correo} onChangeText={setCorreo} maxLength={120} autoComplete="email" keyboardType="email-address" autoCapitalize="none" />
      <Campo etiqueta="Teléfono" value={telefono} onChangeText={setTelefono} maxLength={16} autoComplete="tel" keyboardType="phone-pad" />
      {falla !== '' && <Falla><Texto>{falla}</Texto></Falla>}
      <Boton ocupado={rectificar.isPending} onPress={guardar}>Guardar datos</Boton>
    </Hoja>
  );
}

function Descargas() {
  const avisar = useAvisar();
  const [ocupado, setOcupado] = useState(false);
  const bajar = async (formato: 'csv' | 'json') => {
    setOcupado(true);
    try {
      await compartir(`mis-datos-${hoy()}.${formato}`, await descargar('/v1/titular/datos', { consulta: { formato } }));
    } catch (error) {
      avisar(mensajeDe(error), 'error');
    } finally {
      setOcupado(false);
    }
  };
  return (
    <Hoja>
      <Titulo>Llevarte tus datos</Titulo>
      <Texto suave>Tu contacto, tus permisos y tus cuentas. El CSV se abre en Excel; el JSON sirve para otra aplicación.</Texto>
      <Acciones>
        <Boton clase="claro" ocupado={ocupado} onPress={() => void bajar('csv')}>Guardar CSV</Boton>
        <Boton clase="claro" ocupado={ocupado} onPress={() => void bajar('json')}>Guardar JSON</Boton>
      </Acciones>
    </Hoja>
  );
}

function Solicitudes() {
  const router = useRouter();
  const solicitudes = useSolicitudes();
  return (
    <Hoja>
      <Titulo>Solicitudes</Titulo>
      <Texto suave>Las atiende un analista de soporte y verás aquí su respuesta.</Texto>
      <Consulta consulta={solicitudes} que="tus solicitudes">
        {(lista) => lista.map((s) => (
          <View key={s.id} style={estilos.renglon}>
            <Texto fuerte>{TIPO_SOLICITUD[s.tipo]}: {ESTADO_SOLICITUD[s.estado].toLowerCase()}</Texto>
            <Texto chico suave>Enviada el {fecha(s.creadaEn)}{s.respuesta ? `. Respuesta: ${s.respuesta}` : ''}</Texto>
          </View>
        ))}
      </Consulta>
      <Boton clase="claro" onPress={() => router.push({ pathname: '/solicitud', params: { tipo: 'OPOSICION' } })}>Oponerme a un uso</Boton>
      <Enlace peligro onPress={() => router.push({ pathname: '/solicitud', params: { tipo: 'ELIMINACION' } })}>Eliminar mi cuenta y mis datos</Enlace>
    </Hoja>
  );
}

function Registro() {
  const auditoria = useAuditoria();
  const [todos, setTodos] = useState(false);
  return (
    <Hoja>
      <Titulo>Quién ha visto o cambiado tus datos</Titulo>
      <Consulta consulta={auditoria} que="el registro">
        {(lista) => (
          <>
            {lista.length === 0 && <Texto suave>No hay accesos registrados.</Texto>}
            {(todos ? lista : lista.slice(0, 5)).map((r) => (
              <View key={r.id} style={estilos.renglon}>
                <Texto fuerte>{queHizo(r)}</Texto>
                {detalleDe(r) !== '' && <Texto chico>{detalleDe(r)}</Texto>}
                <Texto chico suave>{quien(r.actor)}, {fechaYHora(r.fecha)}</Texto>
              </View>
            ))}
            {lista.length > 5 && <Enlace onPress={() => setTodos(!todos)}>{todos ? 'Ver menos' : `Ver los últimos ${lista.length}`}</Enlace>}
          </>
        )}
      </Consulta>
    </Hoja>
  );
}

const estilos = StyleSheet.create({
  renglon: { borderTopWidth: 1, borderTopColor: COLOR.renglon, paddingTop: 10, gap: 1 },
});
