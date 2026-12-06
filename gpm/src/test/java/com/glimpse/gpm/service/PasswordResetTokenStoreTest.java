package com.glimpse.gpm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PasswordResetTokenStoreTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private PasswordResetTokenStore store;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        store = new PasswordResetTokenStore(redis);
    }

    @Test
    void emitirGravaSomenteOHashDoTokenComTtlDe15Minutos() {
        String token = store.emitir(7L);

        String hash = PasswordResetTokenStore.sha256(token);
        verify(ops).set(PasswordResetTokenStore.TOKEN_PREFIX + hash, "7", Duration.ofMinutes(15));
        verify(ops).set(PasswordResetTokenStore.USER_PREFIX + "7", hash, Duration.ofMinutes(15));

        ArgumentCaptor<String> chaves = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> valores = ArgumentCaptor.forClass(String.class);
        verify(ops, times(2)).set(chaves.capture(), valores.capture(), any(Duration.class));
        assertFalse(chaves.getAllValues().stream().anyMatch(c -> c.contains(token)), "token puro não pode virar chave");
        assertFalse(valores.getAllValues().contains(token), "token puro não pode ser gravado");
    }

    @Test
    void tokensSaoImprevisiveisEUnicos() {
        String a = store.emitir(1L);
        String b = store.emitir(1L);

        assertNotEquals(a, b);
        assertTrue(a.length() >= 43);
        assertTrue(a.matches("[A-Za-z0-9_-]+"));
    }

    @Test
    void emitirInvalidaOTokenAnteriorDoMesmoUsuario() {
        when(ops.get(PasswordResetTokenStore.USER_PREFIX + "7")).thenReturn("hash-antigo");

        store.emitir(7L);

        verify(redis).delete(PasswordResetTokenStore.TOKEN_PREFIX + "hash-antigo");
    }

    @Test
    void consumirUsaGetAndDeleteAtomicoERetornaOUsuario() {
        String hash = PasswordResetTokenStore.sha256("meu-token");
        when(ops.getAndDelete(PasswordResetTokenStore.TOKEN_PREFIX + hash)).thenReturn("7");

        Optional<Long> resultado = store.consumir("meu-token");

        assertEquals(Optional.of(7L), resultado);
        verify(redis).delete(PasswordResetTokenStore.USER_PREFIX + "7");
    }

    @Test
    void consumirDevolveVazioQuandoTokenNaoExisteOuExpirou() {
        when(ops.getAndDelete(anyString())).thenReturn(null);

        assertTrue(store.consumir("qualquer").isEmpty());
        verify(redis, never()).delete(anyString());
    }

    @Test
    void consumirRejeitaEntradasInvalidasSemConsultarORedis() {
        assertTrue(store.consumir(null).isEmpty());
        assertTrue(store.consumir("  ").isEmpty());
        assertTrue(store.consumir("x".repeat(500)).isEmpty());

        verifyNoInteractions(ops);
    }
}
