package com.glimpse.gpm.service;

import com.glimpse.gpm.entity.Usuario;
import com.glimpse.gpm.exception.TokenInvalidoException;
import com.glimpse.gpm.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AutenticacaoService implements UserDetailsService {

    private static final Logger log = LoggerFactory.getLogger(AutenticacaoService.class);

    private final UsuarioRepository repository;
    private final PasswordResetTokenStore tokenStore;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.base-url}")
    private String baseUrl;

    public AutenticacaoService(UsuarioRepository repository,
                               PasswordResetTokenStore tokenStore,
                               EmailService emailService,
                               PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.tokenStore = tokenStore;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return repository.findByEmail(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado: " + username));
    }

    public void solicitarRecuperacao(String email) {
        repository.findByEmail(email).ifPresent(usuario -> {
            String tokenStr;
            try {
                tokenStr = tokenStore.emitir(usuario.getId());
            } catch (DataAccessException e) {
                // A resposta é sempre 200 (não revela se o e-mail existe), então a falha só é logada
                log.error("Não foi possível gerar o token de recuperação (Redis indisponível): {}", e.getMessage());
                return;
            }

            String link = baseUrl + "/redefinir-senha?token=" + tokenStr;
            emailService.enviarEmailRecuperacao(usuario.getEmail(), link);
        });
    }

    @Transactional
    public void redefinirSenha(String token, String novaSenha) {
        // Token expirado, já usado ou inexistente são indistinguíveis de propósito
        Long usuarioId = tokenStore.consumir(token)
                .orElseThrow(() -> new TokenInvalidoException("Token inválido ou expirado."));

        Usuario usuario = repository.findById(usuarioId)
                .orElseThrow(() -> new TokenInvalidoException("Token inválido ou expirado."));
        usuario.setSenha(passwordEncoder.encode(novaSenha));
        repository.save(usuario);
    }
}