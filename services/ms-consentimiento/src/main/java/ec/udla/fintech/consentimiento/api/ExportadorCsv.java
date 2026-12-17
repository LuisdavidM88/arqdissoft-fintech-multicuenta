package ec.udla.fintech.consentimiento.api;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.consentimiento.aplicacion.DatosTitular;
import ec.udla.fintech.consentimiento.persistencia.Consentimiento;

import java.util.stream.Collectors;

/** Derecho de portabilidad: todos los datos del titular en un CSV que se abre en cualquier hoja de cálculo. */
final class ExportadorCsv {

    static final String ENCABEZADO = "registro,id,banco,descripcion,estado,fecha,valor";

    private ExportadorCsv() {
    }

    static String exportar(DatosTitular datos) {
        StringBuilder csv = new StringBuilder(ENCABEZADO).append('\n');
        fila(csv, "titular", datos.titularId(), "", "nombre=" + texto(datos.nombre()) + "; correo="
                + texto(datos.correo()) + "; telefono=" + texto(datos.telefono()), "", datos.generadoEn(), "");
        for (Consentimiento c : datos.consentimientos()) {
            fila(csv, "consentimiento", c.getId(), c.getBancoId(), c.getFinalidad() + " ("
                    + c.getAlcance().stream().map(Enum::name).collect(Collectors.joining(" y ")) + ")",
                    c.getEstado(), c.getOtorgadoEn(), "vigente hasta " + c.getVigenteHasta());
        }
        if (datos.cuentas() == null) {
            fila(csv, "aviso", "", "", "El servicio de cuentas no respondió; vuelve a descargar más tarde", "", "", "");
        } else {
            for (JsonNode cuenta : datos.cuentas()) {
                String descripcion = cuenta.path("tipo").asText("") + " " + cuenta.path("numeroEnmascarado").asText("")
                        + (cuenta.hasNonNull("alias") ? " " + cuenta.get("alias").asText() : "");
                String valor = cuenta.path("saldo").path("monto").asText("") + " "
                        + cuenta.path("saldo").path("moneda").asText("");
                fila(csv, "cuenta", cuenta.path("id").asText(""), cuenta.path("bancoId").asText(""),
                        descripcion.trim(), "", cuenta.path("vinculadaEn").asText(""), valor.trim());
            }
        }
        return csv.toString();
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor;
    }

    private static void fila(StringBuilder csv, Object... valores) {
        for (int i = 0; i < valores.length; i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(escapar(valores[i] == null ? "" : String.valueOf(valores[i])));
        }
        csv.append('\n');
    }

    /** Comillas cuando hace falta; además evita que una celda empiece con =, +, - o @ (inyección de fórmulas). */
    static String escapar(String valor) {
        String seguro = !valor.isEmpty() && "=+-@".indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
        if (seguro.contains(",") || seguro.contains("\"") || seguro.contains("\n") || seguro.contains(";")) {
            return '"' + seguro.replace("\"", "\"\"") + '"';
        }
        return seguro;
    }
}
