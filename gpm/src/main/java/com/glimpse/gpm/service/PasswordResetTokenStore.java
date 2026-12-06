package com.glimpse.gpm.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Armazena os tokens de redefinição de senha no Redis com expiração automática (TTL).
 * Só o hash SHA-256 do token é gravado: quem ler o Redis não consegue montar um link válido.
 */
@Component
public class PasswordResetTokenStore {

    static final Duration TTL = Duration.ofMinutes(15);
    static final String TOKEN_PREFIX = "gpm:pwreset:token:";
    static final String USER_PREFIX = "gpm:pwreset:user:";
    private static final int TAMANHO_MAXIMO_TOKEN = 128;

    private final StringRedisTemplate redis;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Gera um token novo para o usuário, invalidando o anterior (se houver). Retorna o token em texto puro. */
    public String emitir(Long usuarioId) {
        String token = gerarToken();
        String hash = sha256(token);
        String chaveUsuario = USER_PREFIX + usuarioId;

        String hashAnterior = redis.opsForValue().get(chaveUsuario);
        if (hashAnterior != null) {
            redis.delete(TOKEN_PREFIX + hashAnterior);
        }
        redis.opsForValue().set(TOKEN_PREFIX + hash, usuarioId.toString(), TTL);
        redis.opsForValue().set(chaveUsuario, hash, TTL);
        return token;
    }

    /** Consome o token: leitura e remoção atômicas (GETDEL), então só pode ser usado uma vez. */
    public Optional<Long> consumir(String token) {
        if (token == null || token.isBlank() || token.length() > TAMANHO_MAXIMO_TOKEN) {
            return Optional.empty();
        }
        String valor = redis.opsForValue().getAndDelete(TOKEN_PREFIX + sha256(token));
        if (valor == null) {
            return Optional.empty();
        }
        Long usuarioId = Long.valueOf(valor);
        redis.delete(USER_PREFIX + usuarioId);
        return Optional.of(usuarioId);
    }

    private String gerarToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String valor) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
