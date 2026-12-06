package com.glimpse.gpm.config;

import com.glimpse.gpm.dto.produto.ProdutoResponse;
import com.glimpse.gpm.dto.projeto.ProjetoResponse;
import com.glimpse.gpm.dto.usuario.UsuarioAutenticado;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    public static final String PRODUTOS = "produtos";
    public static final String PRODUTOS_LISTA = "produtosLista";
    public static final String PROJETOS = "projetos";
    public static final String PROJETOS_LISTA = "projetosLista";
    public static final String USUARIO_AUTH = "usuarioAuth";

    private static final Duration TTL_CATALOGO = Duration.ofMinutes(15);
    // TTL curto: limita por quanto tempo uma mudança de papel/exclusão feita fora da API poderia ficar defasada
    private static final Duration TTL_USUARIO_AUTH = Duration.ofSeconds(60);

    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    // Cada cache tem um serializer JSON com tipo explicito (sem default typing),
    // evitando desserializacao polimorfica de classes arbitrarias vindas do Redis.
    @Bean
    public RedisCacheManagerBuilderCustomizer redisCacheCustomizer() {
        return builder -> builder
                .cacheDefaults(base(null, TTL_CATALOGO))
                .withCacheConfiguration(PRODUTOS, base(mapper.constructType(ProdutoResponse.class), TTL_CATALOGO))
                .withCacheConfiguration(PRODUTOS_LISTA, base(listOf(ProdutoResponse.class), TTL_CATALOGO))
                .withCacheConfiguration(PROJETOS, base(mapper.constructType(ProjetoResponse.class), TTL_CATALOGO))
                .withCacheConfiguration(PROJETOS_LISTA, base(listOf(ProjetoResponse.class), TTL_CATALOGO))
                .withCacheConfiguration(USUARIO_AUTH, base(mapper.constructType(UsuarioAutenticado.class), TTL_USUARIO_AUTH));
    }

    private JavaType listOf(Class<?> type) {
        return mapper.getTypeFactory().constructCollectionType(List.class, type);
    }

    private RedisCacheConfiguration base(JavaType valueType, Duration ttl) {
        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .prefixCacheNameWith("gpm:")
                .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()));
        if (valueType == null) {
            return config;
        }
        RedisSerializer<Object> valueSerializer = new JacksonJsonRedisSerializer<>(mapper, valueType);
        return config.serializeValuesWith(SerializationPair.fromSerializer(valueSerializer));
    }

    // Redis indisponivel nao pode derrubar a API: loga e segue para o banco de dados.
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Falha ao ler o cache '{}' (chave {}): {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Falha ao gravar o cache '{}' (chave {}): {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.error("Falha ao invalidar o cache '{}' (chave {}): {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.error("Falha ao limpar o cache '{}': {}", cache.getName(), e.getMessage());
            }
        };
    }
}
