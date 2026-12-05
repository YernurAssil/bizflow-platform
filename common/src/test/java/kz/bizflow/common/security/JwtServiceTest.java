package kz.bizflow.common.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static JwtService service(String secretSeed, String issuer) {
        JwtProperties p = new JwtProperties();
        p.setJwtSecret(Base64.getEncoder().encodeToString(secretSeed.repeat(4).getBytes()));
        p.setIssuer(issuer);
        return new JwtService(p);
    }

    @Test
    void accessTokenRoundTrip() {
        JwtService jwt = service("abcdefgh", "bizflow");
        AuthUser user = new AuthUser(5L, "aigerim", "Айгерим", List.of("MANAGER"), List.of("ORDER_READ"));
        AuthUser parsed = jwt.parseAccessToken(jwt.generateAccessToken(user));
        assertThat(parsed).isEqualTo(user);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String foreign = service("zzzzzzzz", "bizflow")
                .generateAccessToken(new AuthUser(1L, "x", "x", List.of(), List.of()));
        assertThatThrownBy(() -> service("abcdefgh", "bizflow").parseAccessToken(foreign))
                .isInstanceOf(JwtService.InvalidTokenException.class);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        String token = service("abcdefgh", "other").generateAccessToken(new AuthUser(1L, "x", "x", List.of(), List.of()));
        assertThatThrownBy(() -> service("abcdefgh", "bizflow").parseAccessToken(token))
                .isInstanceOf(JwtService.InvalidTokenException.class);
    }

    @Test
    void serviceTokenHasSystemRole() {
        JwtService jwt = service("abcdefgh", "bizflow");
        AuthUser system = jwt.parseAccessToken(jwt.generateServiceToken("workflow-service"));
        assertThat(system.isSystem()).isTrue();
        assertThat(system.permissions()).containsAll(Permissions.ALL);
    }
}
