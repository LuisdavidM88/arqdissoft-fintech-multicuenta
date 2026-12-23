package ec.udla.fintech.gateway.soporte;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Firma tokens con la misma forma que los de Keycloak, para no necesitar Keycloak en estas pruebas. */
public final class Tokens {

    public static final String EMISOR = "http://localhost:8080/auth/realms/fintech";
    private static final RSAKey CLAVE = generar("clave-de-prueba");
    private static final RSAKey CLAVE_AJENA = generar("clave-de-prueba");

    private Tokens() {
    }

    public static String jwks() {
        return new JWKSet(CLAVE.toPublicJWK()).toString();
    }

    public static String cliente(String titular) {
        return firmar(CLAVE, titular, List.of("cliente"), "openid profile email cuentas titular", c -> { });
    }

    public static String soporte(String analista) {
        return firmar(CLAVE, analista, List.of("soporte"), "openid profile email cuentas titular", c -> { });
    }

    public static String con(String titular, List<String> roles, String scopes) {
        return firmar(CLAVE, titular, roles, scopes, c -> { });
    }

    public static String clienteCon(String titular, Consumer<JWTClaimsSet.Builder> cambios) {
        return firmar(CLAVE, titular, List.of("cliente"), "openid cuentas titular", cambios);
    }

    public static String firmadoPorOtro(String titular) {
        return firmar(CLAVE_AJENA, titular, List.of("cliente"), "openid cuentas titular", c -> { });
    }

    private static String firmar(RSAKey clave, String titular, List<String> roles, String scopes,
                                 Consumer<JWTClaimsSet.Builder> cambios) {
        Instant ahora = Instant.now();
        JWTClaimsSet.Builder contenido = new JWTClaimsSet.Builder()
                .issuer(EMISOR).audience("api-fintech").subject(titular)
                .issueTime(Date.from(ahora)).expirationTime(Date.from(ahora.plusSeconds(300)))
                .claim("scope", scopes).claim("realm_access", Map.of("roles", roles));
        cambios.accept(contenido);
        SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(clave.getKeyID()).build(),
                contenido.build());
        try {
            token.sign(new RSASSASigner(clave));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return token.serialize();
    }

    private static RSAKey generar(String id) {
        try {
            return new RSAKeyGenerator(2048).keyID(id).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
