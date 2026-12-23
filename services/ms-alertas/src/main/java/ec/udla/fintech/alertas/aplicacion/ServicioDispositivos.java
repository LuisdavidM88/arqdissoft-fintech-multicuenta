package ec.udla.fintech.alertas.aplicacion;

import ec.udla.fintech.alertas.persistencia.Dispositivo;
import ec.udla.fintech.alertas.persistencia.DispositivoRepositorio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/** Registro de dispositivos móviles para las notificaciones push. */
@Service
public class ServicioDispositivos {

    private final DispositivoRepositorio dispositivos;
    private final Clock reloj;

    public ServicioDispositivos(DispositivoRepositorio dispositivos, Clock reloj) {
        this.dispositivos = dispositivos;
        this.reloj = reloj;
    }

    @Transactional
    public Dispositivo registrar(UUID titularId, String plataforma, String tokenPush) {
        if (!"android".equals(plataforma) && !"ios".equals(plataforma)) {
            throw new IllegalArgumentException("plataforma debe ser android o ios");
        }
        if (tokenPush == null || tokenPush.isBlank() || tokenPush.length() > 200) {
            throw new IllegalArgumentException("tokenPush es obligatorio (máximo 200 caracteres)");
        }
        // El teléfono avisa solo a quien lo usa ahora: si antes lo registró otra persona, deja de recibir ahí sus alertas
        dispositivos.deleteByTokenPushAndTitularIdNot(tokenPush.trim(), titularId);
        if (dispositivos.existsByTitularIdAndTokenPush(titularId, tokenPush.trim())) {
            throw new ConflictoException("DISPOSITIVO_YA_REGISTRADO", "Ese dispositivo ya está registrado.");
        }
        return dispositivos.save(Dispositivo.registrar(titularId, plataforma, tokenPush.trim(), reloj.instant()));
    }
}
