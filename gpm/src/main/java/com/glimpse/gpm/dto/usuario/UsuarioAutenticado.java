package com.glimpse.gpm.dto.usuario;

import com.glimpse.gpm.entity.Usuario;
import com.glimpse.gpm.enums.Role;

/**
 * Dados mínimos do usuário autenticado mantidos em cache (nunca inclui a senha/hash).
 */
public record UsuarioAutenticado(Long id, String nome, String cpf, String email, Role role) {

    public static UsuarioAutenticado from(Usuario usuario) {
        return new UsuarioAutenticado(usuario.getId(), usuario.getNome(), usuario.getCpf(),
                usuario.getEmail(), usuario.getRole());
    }

    /** Reconstrói o principal esperado pelos controllers; a senha fica nula de propósito. */
    public Usuario toPrincipal() {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setNome(nome);
        usuario.setCpf(cpf);
        usuario.setEmail(email);
        usuario.setRole(role);
        return usuario;
    }
}
