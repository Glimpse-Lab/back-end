package com.glimpse.gpm.config;

import com.glimpse.gpm.dto.produto.ProdutoResponse;
import com.glimpse.gpm.dto.projeto.ProjetoResponse;
import com.glimpse.gpm.dto.usuario.UsuarioAutenticado;
import com.glimpse.gpm.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

class CacheConfigTest {

    private RedisCacheConfiguration configOf(String cacheName) {
        RedisCacheManager.RedisCacheManagerBuilder builder =
                RedisCacheManager.builder(mock(RedisConnectionFactory.class));
        new CacheConfig().redisCacheCustomizer().customize(builder);
        RedisCacheManager manager = builder.build();
        manager.afterPropertiesSet();
        RedisCacheConfiguration config = manager.getCacheConfigurations().get(cacheName);
        assertNotNull(config, "cache nao configurado: " + cacheName);
        return config;
    }

    @SuppressWarnings("unchecked")
    private <T> T roundTrip(String cacheName, T value) {
        RedisCacheConfiguration config = configOf(cacheName);
        ByteBuffer bytes = config.getValueSerializationPair().write(value);
        return (T) config.getValueSerializationPair().read(bytes);
    }

    @Test
    void produtosListaSobreviveAoRoundTripJson() {
        List<ProdutoResponse> lista = List.of(
                new ProdutoResponse(1L, "Janela", "desc", 10.5, 3, "spec", 2L, "Janelas", "http://img/1.jpg"));

        List<ProdutoResponse> lido = roundTrip(CacheConfig.PRODUTOS_LISTA, lista);

        assertEquals(1, lido.size());
        assertEquals("Janela", lido.get(0).getNome());
        assertEquals(10.5, lido.get(0).getPreco());
        assertEquals("Janelas", lido.get(0).getCategoriaNome());
    }

    @Test
    void projetoComDatasSobreviveAoRoundTripJson() {
        LocalDateTime agora = LocalDateTime.of(2026, 4, 26, 14, 30);
        ProjetoResponse projeto = new ProjetoResponse(
                7L, "Fachada", "desc", "SP", "a.jpg", 2L, "Fachada", "Vidro", agora, agora, agora);

        ProjetoResponse lido = roundTrip(CacheConfig.PROJETOS, projeto);

        assertEquals(7L, lido.getId());
        assertEquals(agora, lido.getDataProjeto());
        assertEquals(2L, lido.getCategoriaId());
        assertEquals("Fachada", lido.getCategoriaNome());
    }

    @Test
    void usuarioAuthTemTtlCurtoESemSenha() {
        RedisCacheConfiguration config = configOf(CacheConfig.USUARIO_AUTH);
        assertEquals(Duration.ofSeconds(60), config.getTtlFunction().getTimeToLive(Object.class, null));

        UsuarioAutenticado lido = roundTrip(CacheConfig.USUARIO_AUTH,
                new UsuarioAutenticado(5L, "Ana", "12345678900", "ana@gpm.com", Role.ADMIN));

        assertEquals(5L, lido.id());
        assertEquals("ana@gpm.com", lido.email());
        assertEquals(Role.ADMIN, lido.role());
        assertNull(lido.toPrincipal().getPassword());

        String json = new String(config.getValueSerializationPair()
                .write(lido).array(), java.nio.charset.StandardCharsets.UTF_8).toLowerCase();
        assertFalse(json.contains("senha") || json.contains("password"));
    }

    @Test
    void cachesDeCatalogoTemTtlEPrefixo() {
        for (String nome : List.of(CacheConfig.PRODUTOS, CacheConfig.PRODUTOS_LISTA,
                CacheConfig.PROJETOS, CacheConfig.PROJETOS_LISTA)) {
            RedisCacheConfiguration config = configOf(nome);
            assertEquals(Duration.ofMinutes(15), config.getTtlFunction().getTimeToLive(Object.class, null));
            assertEquals("gpm:" + nome + "::", config.getKeyPrefixFor(nome));
        }
    }
}
