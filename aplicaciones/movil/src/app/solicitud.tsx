import { randomUUID } from 'expo-crypto';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';
import { useCrearSolicitud } from '../api/consultas';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { Boton, Campo, Falla, Hoja, Texto, Titulo } from '../componentes/basicos';
import { Pantalla } from '../componentes/Pantalla';

export default function NuevaSolicitud() {
  const router = useRouter();
  const elimina = useLocalSearchParams<{ tipo: string }>().tipo === 'ELIMINACION';
  const crear = useCrearSolicitud();
  const avisar = useAvisar();
  const [llave] = useState(randomUUID);
  const [motivo, setMotivo] = useState('');
  const [falla, setFalla] = useState('');
  const enviar = () => {
    if (!elimina && !motivo.trim()) return setFalla('Escribe a qué uso te opones.');
    crear.mutate({ tipo: elimina ? 'ELIMINACION' : 'OPOSICION', motivo: motivo.trim() || undefined, llave }, {
      onSuccess: () => { avisar('Solicitud enviada.'); router.back(); },
      onError: (error) => setFalla(mensajeDe(error)),
    });
  };
  return (
    <Pantalla refrescable={false}>
      <Hoja>
        <Titulo>{elimina ? 'Eliminar mi cuenta y mis datos' : 'Oponerme a un uso de mis datos'}</Titulo>
        <Texto>{elimina
          ? 'Cuando soporte la atienda se retirarán tus permisos, se borrarán tus cuentas, movimientos y contacto, y no podrás volver a iniciar sesión. No se puede deshacer. Si quieres guardar algo, descárgalo antes.'
          : 'Cuéntanos qué uso no quieres. Si es sobre un banco, puedes retirar ese permiso ahora mismo en Bancos.'}</Texto>
        <Campo etiqueta={elimina ? 'Motivo (opcional)' : '¿A qué te opones?'} value={motivo} onChangeText={setMotivo} multiline maxLength={500} />
        {falla !== '' && <Falla><Texto>{falla}</Texto></Falla>}
        <Boton clase={elimina ? 'peligro' : 'principal'} ocupado={crear.isPending} onPress={enviar}>Enviar solicitud</Boton>
        <Boton clase="claro" onPress={() => router.back()}>Cancelar</Boton>
      </Hoja>
    </Pantalla>
  );
}
