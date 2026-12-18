package ec.udla.fintech.alertas.dominio;

/** Señales con las que la función detectora marca un movimiento como inusual. */
public enum Senal {
    /** El débito supera varias veces el promedio de los 30 días anteriores. */
    MONTO_ATIPICO,
    /** El débito ocurrió de madrugada (hora de Ecuador). */
    HORARIO_NOCTURNO,
    /** El débito supera el monto elevado configurado, aunque no haya historial con qué comparar. */
    MONTO_ELEVADO
}
