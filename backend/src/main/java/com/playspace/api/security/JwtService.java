package com.playspace.api.security;

import com.playspace.api.user.AppUser;
import com.playspace.api.settings.PlatformSettingsRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.WeakKeyException;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;
    private final long fallbackExpirationMinutes;
    private final PlatformSettingsRepository settings;

    public JwtService(
            @Value("${app.jwt.secret:}") String secret,
            @Value("${app.jwt.expiration-minutes:120}") long expirationMinutes,
            Environment environment,
            PlatformSettingsRepository settings
    ) {
        this.key = signingKey(secret, environment);
        if (expirationMinutes <= 0) {
            throw new IllegalStateException("A expiração padrão do JWT deve ser maior que zero.");
        }
        this.fallbackExpirationMinutes = expirationMinutes;
        this.settings = settings;
    }

    public String generate(AppUser user) {
        var now = Instant.now();
        return Jwts.builder()
                .subject(user.getEmail())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expirationMinutes() * 60)))
                .signWith(key)
                .compact();
    }

    public String subject(String token) {
        return claims(token).getSubject();
    }

    public boolean valid(String token) {
        return claims(token).getExpiration().after(new Date());
    }

    private Claims claims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private long expirationMinutes() {
        return settings.findFirstByOrderByIdAsc()
                .map(item -> (long) item.getSessionMinutes())
                .filter(value -> value > 0)
                .orElse(fallbackExpirationMinutes);
    }

    private SecretKey signingKey(String configuredSecret, Environment environment) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            if (!environment.acceptsProfiles(Profiles.of("demo"))) {
                throw new IllegalStateException(
                        "JWT_SECRET é obrigatório fora do profile demo e deve possuir ao menos 256 bits."
                );
            }
            var bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            return Keys.hmacShaKeyFor(bytes);
        }
        try {
            return Keys.hmacShaKeyFor(configuredSecret.getBytes(StandardCharsets.UTF_8));
        } catch (WeakKeyException exception) {
            throw new IllegalStateException("JWT_SECRET deve possuir ao menos 256 bits.", exception);
        }
    }
}
