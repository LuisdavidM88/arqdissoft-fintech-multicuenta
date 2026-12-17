package ec.udla.fintech.cuentas.persistencia;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.List;

/** Guarda la lista de resultados por banco como JSON en una columna de texto. */
@Converter
public class ConversorResultadosBanco implements AttributeConverter<List<ResultadoBanco>, String> {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<List<ResultadoBanco>> TIPO = new TypeReference<>() {
    };

    @Override
    public String convertToDatabaseColumn(List<ResultadoBanco> resultados) {
        try {
            return JSON.writeValueAsString(resultados == null ? List.of() : resultados);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir el resultado a JSON", e);
        }
    }

    @Override
    public List<ResultadoBanco> convertToEntityAttribute(String texto) {
        try {
            return texto == null ? List.of() : JSON.readValue(texto, TIPO);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo leer el resultado guardado", e);
        }
    }
}
