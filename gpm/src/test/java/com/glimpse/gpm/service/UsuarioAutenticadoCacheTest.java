package com.glimpse.gpm.service;

import com.glimpse.gpm.config.CacheConfig;
import com.glimpse.gpm.dto.usuario.UpdateUsuarioRequest;
import com.glimpse.gpm.entity.Usuario;
import com.glimpse.gpm.enums.Role;
import com.glimpse.gpm.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(UsuarioAutenticadoCacheTest.Config.class)
class UsuarioAutenticadoCacheTest {

    @Configuration
    @EnableCaching
    static class Config {
        @Bean CacheManager cacheManager() { return new ConcurrentMapCacheManager(CacheConfig.USUARIO_AUTH); }
        @Bean UsuarioRepository usuarioRepository() { return mock(UsuarioRepository.class); }
        @Bean PasswordEncoder passwordEncoder() { return mock(PasswordEncoder.class); }
        @Bean UsuarioAutenticadoService usuarioAutenticadoService(UsuarioRepository r) {
            return new UsuarioAutenticadoService(r);
        }
        @Bean UsuarioService usuarioService(UsuarioRepository r, PasswordEncoder p) {
            return new UsuarioService(r, p);
        }
    }

    @Autowired UsuarioAutenticadoService autenticadoService;
    @Autowired UsuarioService usuarioService;
    @Autowired UsuarioRepository repository;
    @Autowired CacheManager cacheManager;

    private Usuario usuario(Role role) {
        Usuario u = new Usuario();
        u.setId(1L);
        u.setNome("Ana");
        u.setCpf("123");
        u.setEmail("ana@gpm.com");
        u.setSenha("hash");
        u.setRole(role);
        return u;
    }

    @BeforeEach
    void limpar() {
        reset(repository);
        cacheManager.getCache(CacheConfig.USUARIO_AUTH).clear();
    }

    @Test
    void segundaBuscaNaoVaiAoBanco() {
        when(repository.findByEmail("ana@gpm.com")).thenReturn(Optional.of(usuario(Role.ADMIN)));

        autenticadoService.buscarPorEmail("ana@gpm.com");
        var segunda = autenticadoService.buscarPorEmail("ana@gpm.com");

        assertEquals(Role.ADMIN, segunda.orElseThrow().role());
        verify(repository, times(1)).findByEmail("ana@gpm.com");
    }

    @Test
    void usuarioInexistenteNaoEhCacheado() {
        when(repository.findByEmail("x@gpm.com")).thenReturn(Optional.empty());

        assertTrue(autenticadoService.buscarPorEmail("x@gpm.com").isEmpty());
        assertTrue(autenticadoService.buscarPorEmail("x@gpm.com").isEmpty());

        verify(repository, times(2)).findByEmail("x@gpm.com");
    }

    @Test
    void rebaixarRoleInvalidaOCacheEapermissaoMudaNaHora() {
        Usuario admin = usuario(Role.ADMIN);
        when(repository.findByEmail("ana@gpm.com")).thenReturn(Optional.of(admin));
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        when(repository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
        assertEquals(Role.ADMIN, autenticadoService.buscarPorEmail("ana@gpm.com").orElseThrow().role());

        UpdateUsuarioRequest req = new UpdateUsuarioRequest();
        req.setRole(Role.PADRAO);
        usuarioService.atualizarParcial(1L, req);

        assertEquals(Role.PADRAO, autenticadoService.buscarPorEmail("ana@gpm.com").orElseThrow().role());
        verify(repository, times(2)).findByEmail("ana@gpm.com");
    }

    @Test
    void excluirUsuarioInvalidaOCacheEoAcessoCaiNaHora() {
        when(repository.findByEmail("ana@gpm.com")).thenReturn(Optional.of(usuario(Role.ADMIN)));
        autenticadoService.buscarPorEmail("ana@gpm.com");

        when(repository.existsById(1L)).thenReturn(true);
        usuarioService.deletar(1L);
        when(repository.findByEmail("ana@gpm.com")).thenReturn(Optional.empty());

        assertTrue(autenticadoService.buscarPorEmail("ana@gpm.com").isEmpty());
    }

    @Test
    void atualizarCompletoTambemInvalidaOCache() {
        Usuario u = usuario(Role.PADRAO);
        when(repository.findByEmail("ana@gpm.com")).thenReturn(Optional.of(u));
        when(repository.findById(1L)).thenReturn(Optional.of(u));
        when(repository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
        autenticadoService.buscarPorEmail("ana@gpm.com");

        Usuario novo = new Usuario();
        novo.setRole(Role.ADMIN);
        usuarioService.atualizar(1L, novo);

        assertEquals(Role.ADMIN, autenticadoService.buscarPorEmail("ana@gpm.com").orElseThrow().role());
    }
}
