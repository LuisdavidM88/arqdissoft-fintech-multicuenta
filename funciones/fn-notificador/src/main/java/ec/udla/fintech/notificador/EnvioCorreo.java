package ec.udla.fintech.notificador;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Envía la alerta por correo (SMTP). */
@Component
public class EnvioCorreo {

    private final JavaMailSender correo;
    private final String remitente;

    public EnvioCorreo(JavaMailSender correo, PropiedadesNotificador propiedades) {
        this.correo = correo;
        this.remitente = propiedades.remitente();
    }

    public void enviar(AlertaCreada alerta, Contacto contacto) {
        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom(remitente);
        mensaje.setTo(contacto.correo());
        mensaje.setSubject("Alerta: " + Textos.TITULO.toLowerCase() + " (" + Textos.importe(alerta) + ")");
        mensaje.setText(Textos.correo(alerta, contacto.nombre()));
        correo.send(mensaje);
    }
}
