package com.glimpse.gpm.security;

import com.glimpse.gpm.dto.usuario.UsuarioAutenticado;
import com.glimpse.gpm.entity.Usuario;
import com.glimpse.gpm.enums.Role;
import com.glimpse.gpm.service.TokenService;
import com.glimpse.gpm.service.UsuarioAutenticadoService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecurityFilterTest {

    private final TokenService tokenService = mock(TokenService.class);
    private final UsuarioAutenticadoService usuarios = mock(UsuarioAutenticadoService.class);
    private final SecurityFilter filter = new SecurityFilter(tokenService, usuarios);
    private final FilterChain chain = mock(FilterChain.class);

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest comToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer abc");
        return request;
    }

    @Test
    void tokenValidoAutenticaComPrincipalUsuarioSemSenhaEcomRole() throws Exception {
        when(tokenService.isTokenValid("abc")).thenReturn(true);
        when(tokenService.getSubject("abc")).thenReturn("ana@gpm.com");
        when(usuarios.buscarPorEmail("ana@gpm.com")).thenReturn(
                Optional.of(new UsuarioAutenticado(1L, "Ana", "123", "ana@gpm.com", Role.ADMIN)));

        filter.doFilter(comToken(), new MockHttpServletResponse(), chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        Usuario principal = assertInstanceOf(Usuario.class, auth.getPrincipal());
        assertEquals(1L, principal.getId());
        assertEquals(Role.ADMIN, principal.getRole());
        assertNull(principal.getPassword());
        assertTrue(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
        verify(chain).doFilter(any(), any());
    }

    @Test
    void usuarioInexistenteSegueSemAutenticacao() throws Exception {
        when(tokenService.isTokenValid("abc")).thenReturn(true);
        when(tokenService.getSubject("abc")).thenReturn("fantasma@gpm.com");
        when(usuarios.buscarPorEmail("fantasma@gpm.com")).thenReturn(Optional.empty());

        filter.doFilter(comToken(), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(any(), any());
    }

    @Test
    void tokenInvalidoNaoConsultaUsuario() throws Exception {
        when(tokenService.isTokenValid("abc")).thenReturn(false);

        filter.doFilter(comToken(), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(usuarios);
        verify(chain).doFilter(any(), any());
    }
}
