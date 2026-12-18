package ec.udla.fintech.recomendaciones.soporte;

import java.time.Duration;
import java.util.function.BooleanSupplier;

/** Espera a que se cumpla una condición asíncrona (eventos, consumidores) sin pausas fijas. */
public final class Esperar {

    private Esperar() {
    }

    public static void hasta(Duration limite, BooleanSupplier condicion) {
        long fin = System.nanoTime() + limite.toNanos();
        while (System.nanoTime() < fin) {
            if (condicion.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Espera interrumpida", e);
            }
        }
        if (!condicion.getAsBoolean()) {
            throw new AssertionError("La condición no se cumplió en " + limite.toMillis() + " ms");
        }
    }
}
