package ec.udla.fintech.consentimiento.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExportadorCsvTest {

    @Test
    void escapaComasComillasYFormulas() {
        assertThat(ExportadorCsv.escapar("simple")).isEqualTo("simple");
        assertThat(ExportadorCsv.escapar("a,b")).isEqualTo("\"a,b\"");
        assertThat(ExportadorCsv.escapar("dijo \"hola\"")).isEqualTo("\"dijo \"\"hola\"\"\"");
        assertThat(ExportadorCsv.escapar("=SUMA(A1)")).isEqualTo("'=SUMA(A1)");
        assertThat(ExportadorCsv.escapar("+593991234567")).isEqualTo("'+593991234567");
    }
}
