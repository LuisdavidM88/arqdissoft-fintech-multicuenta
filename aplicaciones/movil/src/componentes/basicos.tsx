import type { ReactNode } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View, type TextInputProps, type TextProps, type ViewProps } from 'react-native';
import type { BancoId } from '../api/tipos';
import { COLOR, COLOR_BANCO, LETRA } from '../tema';
import { NOMBRE_BANCO } from '../textos';

interface PropiedadesTexto extends TextProps { fuerte?: boolean; suave?: boolean; chico?: boolean }

export function Texto({ fuerte, suave, chico, style, ...resto }: PropiedadesTexto) {
  return <Text {...resto} style={[estilos.texto, fuerte && estilos.fuerte, suave && estilos.suave, chico && estilos.chico, style]} />;
}

export function Titulo({ nivel = 2, style, ...resto }: TextProps & { nivel?: 1 | 2 | 3 }) {
  return <Text accessibilityRole="header" {...resto} style={[estilos.titulo, estilos[`titulo${nivel}`], style]} />;
}

export function Hoja({ style, ...resto }: ViewProps) {
  return <View {...resto} style={[estilos.hoja, style]} />;
}

interface PropiedadesBoton {
  children: string;
  onPress: () => void;
  clase?: 'principal' | 'claro' | 'peligro';
  ocupado?: boolean;
  /** Lo que dice el lector de pantalla cuando el texto del botón no basta. */
  etiqueta?: string;
}

export function Boton({ children, onPress, clase = 'principal', ocupado = false, etiqueta }: PropiedadesBoton) {
  return (
    <Pressable
      accessibilityRole="button" accessibilityLabel={etiqueta} accessibilityState={{ disabled: ocupado }} disabled={ocupado} onPress={onPress}
      style={({ pressed }) => [estilos.boton, clase === 'claro' && estilos.botonClaro, clase === 'peligro' && estilos.botonPeligro, (pressed || ocupado) && estilos.tenue]}
    >
      <Text style={[estilos.botonTexto, clase === 'claro' && { color: COLOR.accion }]}>{children}</Text>
    </Pressable>
  );
}

export function Enlace({ children, onPress, peligro, etiqueta, ocupado }: { children: string; onPress: () => void; peligro?: boolean; etiqueta?: string; ocupado?: boolean }) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={etiqueta} accessibilityState={{ disabled: Boolean(ocupado) }} disabled={ocupado}
      onPress={onPress} style={({ pressed }) => [estilos.enlace, pressed && estilos.tenue]}>
      <Text style={[estilos.enlaceTexto, peligro && { color: COLOR.peligro }]}>{children}</Text>
    </Pressable>
  );
}

export function Acciones({ children }: { children: ReactNode }) {
  return <View style={estilos.acciones}>{children}</View>;
}

export function Banco({ id }: { id: BancoId }) {
  return (
    <View style={estilos.banco}>
      <View style={[estilos.bancoMarca, { backgroundColor: COLOR_BANCO[id] }]} />
      <Texto chico suave>{NOMBRE_BANCO[id]}</Texto>
    </View>
  );
}

export function Falla({ children }: { children: ReactNode }) {
  return <View accessibilityRole="alert" style={estilos.falla}>{children}</View>;
}

export function Cargando({ que }: { que: string }) {
  return (
    <View style={estilos.cargando}>
      <ActivityIndicator color={COLOR.accion} />
      <Texto suave>Cargando {que}…</Texto>
    </View>
  );
}

export function Campo({ etiqueta, ayuda, ...resto }: TextInputProps & { etiqueta: string; ayuda?: string }) {
  return (
    <View style={estilos.campo}>
      <Texto fuerte>{etiqueta}</Texto>
      <TextInput accessibilityLabel={etiqueta} accessibilityHint={ayuda} placeholderTextColor={COLOR.suave} {...resto}
        style={[estilos.entrada, resto.multiline && estilos.entradaAlta]} />
      {ayuda && <Texto chico suave>{ayuda}</Texto>}
    </View>
  );
}

interface PropiedadesOpcion { marcada: boolean; alCambiar: () => void; nombre: string; explicacion?: string; unica?: boolean; fija?: boolean; banco?: BancoId; suelta?: boolean }

/** Casilla, o una de varias opciones con `unica`; `suelta` es una frase larga, sin negrita. Toda la fila responde al toque. */
export function Opcion({ marcada, alCambiar, nombre, explicacion, unica, fija, banco, suelta }: PropiedadesOpcion) {
  return (
    <Pressable
      accessibilityRole={unica ? 'radio' : 'checkbox'} accessibilityState={{ checked: marcada, disabled: Boolean(fija) }}
      accessibilityLabel={explicacion ? `${nombre}. ${explicacion}` : nombre} disabled={fija} onPress={alCambiar}
      style={[estilos.opcion, banco && [estilos.opcionBanco, { borderLeftColor: COLOR_BANCO[banco] }], banco && marcada && estilos.opcionElegida]}
    >
      <View style={[estilos.casilla, unica && estilos.redonda, marcada && !unica && estilos.casillaMarcada, fija && estilos.tenue]}>
        {marcada && (unica ? <View style={estilos.punto} /> : <Text style={estilos.visto}>✓</Text>)}
      </View>
      <View style={estilos.opcionTexto}>
        <Texto fuerte={!suelta}>{nombre}</Texto>
        {explicacion && <Texto chico suave>{explicacion}</Texto>}
      </View>
    </Pressable>
  );
}

const estilos = StyleSheet.create({
  texto: { fontFamily: LETRA.texto, fontSize: 16, lineHeight: 23, color: COLOR.tinta },
  fuerte: { fontFamily: LETRA.fuerte },
  suave: { color: COLOR.suave },
  chico: { fontSize: 14.5, lineHeight: 20 },
  titulo: { fontFamily: LETRA.titulo, color: COLOR.tinta, fontVariant: ['lining-nums'] },
  titulo1: { fontSize: 28, lineHeight: 34 },
  titulo2: { fontSize: 21, lineHeight: 26 },
  titulo3: { fontSize: 18, lineHeight: 23 },
  hoja: { backgroundColor: COLOR.hoja, padding: 18, gap: 12, borderRadius: 3 },
  boton: { minHeight: 46, paddingHorizontal: 18, justifyContent: 'center', alignItems: 'center', borderRadius: 4, borderWidth: 1, borderColor: COLOR.accion, backgroundColor: COLOR.accion },
  botonClaro: { backgroundColor: 'transparent' },
  botonPeligro: { backgroundColor: COLOR.peligro, borderColor: COLOR.peligro },
  botonTexto: { fontFamily: LETRA.fuerte, fontSize: 16, color: COLOR.blanco },
  tenue: { opacity: 0.6 },
  enlace: { minHeight: 44, justifyContent: 'center' },
  enlaceTexto: { fontFamily: LETRA.texto, fontSize: 16, color: COLOR.accion, textDecorationLine: 'underline' },
  acciones: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', columnGap: 14, rowGap: 8 },
  banco: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  bancoMarca: { width: 5, height: 14 },
  falla: { backgroundColor: COLOR.peligroFondo, borderLeftWidth: 4, borderLeftColor: COLOR.peligro, padding: 14, gap: 10 },
  cargando: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingVertical: 10 },
  campo: { gap: 6 },
  entrada: { minHeight: 48, borderWidth: 1, borderColor: COLOR.borde, borderRadius: 4, paddingHorizontal: 12, fontFamily: LETRA.texto, fontSize: 17, color: COLOR.tinta, backgroundColor: COLOR.hoja },
  entradaAlta: { minHeight: 110, paddingTop: 10, textAlignVertical: 'top' },
  opcion: { flexDirection: 'row', gap: 12, paddingVertical: 6, minHeight: 44 },
  opcionBanco: { borderWidth: 1, borderLeftWidth: 8, borderColor: COLOR.borde, borderRadius: 3, padding: 12, alignItems: 'center' },
  opcionElegida: { borderTopColor: COLOR.accion, borderRightColor: COLOR.accion, borderBottomColor: COLOR.accion, backgroundColor: COLOR.consejo },
  // Se encoge si hace falta, pero parte del ancho de su texto: con flex: 1 desaparece cuando varias opciones comparten fila
  opcionTexto: { flexShrink: 1, gap: 1 },
  casilla: { width: 24, height: 24, borderWidth: 2, borderColor: COLOR.accion, borderRadius: 4, alignItems: 'center', justifyContent: 'center', backgroundColor: COLOR.hoja },
  redonda: { borderRadius: 12 },
  casillaMarcada: { backgroundColor: COLOR.accion },
  punto: { width: 12, height: 12, borderRadius: 6, backgroundColor: COLOR.accion },
  visto: { color: COLOR.blanco, fontSize: 15, lineHeight: 18, fontWeight: '700' },
});
