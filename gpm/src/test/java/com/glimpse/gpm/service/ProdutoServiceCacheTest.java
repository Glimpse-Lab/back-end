package com.glimpse.gpm.service;

import com.glimpse.gpm.config.CacheConfig;
import com.glimpse.gpm.entity.Categoria;
import com.glimpse.gpm.entity.Produto;
import com.glimpse.gpm.repository.CategoriaRepository;
import com.glimpse.gpm.repository.ProdutoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(ProdutoServiceCacheTest.Config.class)
class ProdutoServiceCacheTest {

    @Configuration
    @EnableCaching
    static class Config {
        @Bean CacheManager cacheManager() {
            return new ConcurrentMapCacheManager(CacheConfig.PRODUTOS, CacheConfig.PRODUTOS_LISTA);
        }
        @Bean ProdutoRepository produtoRepository() { return mock(ProdutoRepository.class); }
        @Bean CategoriaRepository categoriaRepository() { return mock(CategoriaRepository.class); }
        @Bean FileUploadService fileUploadService() { return mock(FileUploadService.class); }
        @Bean ProdutoService produtoService(ProdutoRepository r, CategoriaRepository c, FileUploadService f) {
            return new ProdutoService(r, c, f);
        }
    }

    @Autowired ProdutoService service;
    @Autowired ProdutoRepository repository;
    @Autowired CategoriaRepository categoriaRepository;
    @Autowired CacheManager cacheManager;

    private Produto produto(long id, String nome) {
        Categoria cat = new Categoria();
        cat.setId(1L);
        cat.setNome("Janelas");
        Produto p = new Produto();
        p.setId(id);
        p.setNome(nome);
        p.setPreco(10.0);
        p.setQuantidadeEstoque(1);
        p.setCategoria(cat);
        return p;
    }

    @BeforeEach
    void limpar() {
        reset(repository, categoriaRepository);
        cacheManager.getCacheNames().forEach(n -> cacheManager.getCache(n).clear());
    }

    @Test
    void listaVaiAoBancoSomenteNaPrimeiraChamada() {
        when(repository.findAll()).thenReturn(List.of(produto(1, "A")));

        service.listarProdutosResponse();
        service.listarProdutosResponse();

        verify(repository, times(1)).findAll();
    }

    @Test
    void buscaPorIdUsaCacheEnaoCacheiaInexistente() {
        when(repository.findById(1L)).thenReturn(Optional.of(produto(1, "A")));
        when(repository.findById(99L)).thenReturn(Optional.empty());

        service.buscarProdutoResponsePorId(1L);
        assertEquals("A", service.buscarProdutoResponsePorId(1L).orElseThrow().getNome());
        verify(repository, times(1)).findById(1L);

        assertTrue(service.buscarProdutoResponsePorId(99L).isEmpty());
        assertTrue(service.buscarProdutoResponsePorId(99L).isEmpty());
        verify(repository, times(2)).findById(99L);
    }

    @Test
    void escritaInvalidaOCache() {
        when(repository.findAll()).thenReturn(List.of(produto(1, "A")));
        when(repository.findById(1L)).thenReturn(Optional.of(produto(1, "A")));
        service.listarProdutosResponse();
        service.buscarProdutoResponsePorId(1L);

        when(repository.existsById(1L)).thenReturn(true);
        service.excluir(1L);

        when(repository.findAll()).thenReturn(List.of());
        assertTrue(service.listarProdutosResponse().isEmpty());
        verify(repository, times(2)).findAll();
        service.buscarProdutoResponsePorId(1L);
        verify(repository, times(2)).findById(1L);
    }

    @Test
    void salvarEatualizarInvalidamOCache() {
        when(repository.findAll()).thenReturn(List.of(produto(1, "A")));
        service.listarProdutosResponse();

        Produto novo = produto(2, "B");
        when(repository.existsByNome("B")).thenReturn(false);
        when(categoriaRepository.findById(1L)).thenReturn(Optional.of(novo.getCategoria()));
        when(repository.save(any(Produto.class))).thenReturn(novo);
        service.salvar(novo);

        service.listarProdutosResponse();
        verify(repository, times(2)).findAll();

        Produto existente = produto(1, "A");
        when(repository.findById(1L)).thenReturn(Optional.of(existente));
        when(repository.save(any(Produto.class))).thenReturn(existente);
        service.atualizar(1L, produto(1, "A"));

        service.listarProdutosResponse();
        verify(repository, times(3)).findAll();
    }
}
