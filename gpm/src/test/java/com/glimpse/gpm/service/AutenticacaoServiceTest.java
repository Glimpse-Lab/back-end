package com.glimpse.gpm.service;

import com.glimpse.gpm.entity.Usuario;
import com.glimpse.gpm.exception.TokenInvalidoException;
import com.glimpse.gpm.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AutenticacaoServiceTest {

    @Mock
    private UsuarioRepository repository;

    @Mock
    private PasswordResetTokenStore tokenStore;

    @Mock
    private EmailService emailService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AutenticacaoService service;

    private Usuario usuario;

    @BeforeEach
    void setUp() {
        usuario = new Usuario();
        usuario.setId(7L);
        usuario.setEmail("admin@gpm.com");
        usuario.setSenha("senhaAntiga");
    }

    @Test
    void solicitarRecuperacao_DeveGerarTokenEEnviarEmail_QuandoUsuarioExistir() {
        when(repository.findByEmail(usuario.getEmail())).thenReturn(Optional.of(usuario));
        when(tokenStore.emitir(7L)).thenReturn("token-gerado");

        service.solicitarRecuperacao(usuario.getEmail());

        verify(tokenStore, times(1)).emitir(7L);
        verify(emailService, times(1)).enviarEmailRecuperacao(eq(usuario.getEmail()), contains("token-gerado"));
    }

    @Test
    void solicitarRecuperacao_NaoDeveFazerNada_QuandoUsuarioNaoExistir() {
        when(repository.findByEmail("ninguem@gpm.com")).thenReturn(Optional.empty());

        service.solicitarRecuperacao("ninguem@gpm.com");

        verifyNoInteractions(tokenStore, emailService);
    }

    @Test
    void solicitarRecuperacao_NaoDeveLancarNemEnviarEmail_QuandoRedisIndisponivel() {
        when(repository.findByEmail(usuario.getEmail())).thenReturn(Optional.of(usuario));
        when(tokenStore.emitir(7L)).thenThrow(new RedisConnectionFailureException("fora do ar"));

        assertDoesNotThrow(() -> service.solicitarRecuperacao(usuario.getEmail()));

        verify(emailService, never()).enviarEmailRecuperacao(anyString(), anyString());
    }

    @Test
    void redefinirSenha_DeveAtualizarSenha_QuandoTokenValido() {
        when(tokenStore.consumir("token-valido")).thenReturn(Optional.of(7L));
        when(repository.findById(7L)).thenReturn(Optional.of(usuario));
        when(passwordEncoder.encode("novaSenha123")).thenReturn("novaSenhaHash");

        service.redefinirSenha("token-valido", "novaSenha123");

        assertEquals("novaSenhaHash", usuario.getSenha());
        verify(repository, times(1)).save(usuario);
    }

    @Test
    void redefinirSenha_DeveLancarException_QuandoTokenInvalidoOuExpirado() {
        when(tokenStore.consumir("token-ruim")).thenReturn(Optional.empty());

        TokenInvalidoException exception = assertThrows(TokenInvalidoException.class,
                () -> service.redefinirSenha("token-ruim", "novaSenha123"));

        assertEquals("Token inválido ou expirado.", exception.getMessage());
        verify(repository, never()).save(any(Usuario.class));
    }

    @Test
    void redefinirSenha_DeveLancarException_QuandoUsuarioDoTokenNaoExisteMais() {
        when(tokenStore.consumir("token-valido")).thenReturn(Optional.of(99L));
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(TokenInvalidoException.class, () -> service.redefinirSenha("token-valido", "novaSenha123"));

        verify(repository, never()).save(any(Usuario.class));
    }
}
