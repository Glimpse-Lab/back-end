package com.glimpse.gpm.service;

import com.glimpse.gpm.config.CacheConfig;
import com.glimpse.gpm.dto.usuario.UsuarioAutenticado;
import com.glimpse.gpm.repository.UsuarioRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class UsuarioAutenticadoService {

    private final UsuarioRepository repository;

    public UsuarioAutenticadoService(UsuarioRepository repository) {
        this.repository = repository;
    }

    // Usuário inexistente não é cacheado (unless), então exclusões valem na hora.
    @Cacheable(cacheNames = CacheConfig.USUARIO_AUTH, key = "#email", unless = "#result == null")
    public Optional<UsuarioAutenticado> buscarPorEmail(String email) {
        return repository.findByEmail(email).map(UsuarioAutenticado::from);
    }
}
