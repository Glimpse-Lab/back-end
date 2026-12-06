package com.glimpse.gpm.service;

import com.glimpse.gpm.config.CacheConfig;
import com.glimpse.gpm.dto.produto.ProdutoResponse;
import com.glimpse.gpm.entity.Categoria;
import com.glimpse.gpm.entity.Produto;
import com.glimpse.gpm.exception.DadosInvalidosException;
import com.glimpse.gpm.exception.RecursoNaoEncontradoException;
import com.glimpse.gpm.repository.CategoriaRepository;
import com.glimpse.gpm.repository.ProdutoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ProdutoService {

    private final ProdutoRepository repository;
    private final CategoriaRepository categoriaRepository;
    private final FileUploadService fileUploadService;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    public ProdutoService(ProdutoRepository repository,
                          CategoriaRepository categoriaRepository,
                          FileUploadService fileUploadService) {
        this.repository = repository;
        this.categoriaRepository = categoriaRepository;
        this.fileUploadService = fileUploadService;
    }

    @CacheEvict(cacheNames = {CacheConfig.PRODUTOS, CacheConfig.PRODUTOS_LISTA}, allEntries = true)
    public Produto salvar(Produto produto) {
        if (produto.getNome() == null || produto.getNome().trim().isEmpty()) {
            throw new DadosInvalidosException("O nome do produto é obrigatório.");
        }
        if (produto.getPreco() == null || produto.getPreco() <= 0) {
            throw new DadosInvalidosException("O preço do produto deve ser maior que zero.");
        }
        if (produto.getQuantidadeEstoque() == null || produto.getQuantidadeEstoque() < 0) {
            throw new DadosInvalidosException("A quantidade em estoque não pode ser negativa.");
        }
        if (repository.existsByNome(produto.getNome())) {
            throw new DadosInvalidosException("Já existe um produto cadastrado com esse nome.");
        }
        if (produto.getCategoria() == null || produto.getCategoria().getId() == null) {
            throw new DadosInvalidosException("A categoria do produto é obrigatória.");
        }

        Long catId = produto.getCategoria().getId();
        var categoriaOpt = categoriaRepository.findById(catId);
        if (categoriaOpt.isEmpty()) {
            throw new RecursoNaoEncontradoException("Categoria não encontrada para o ID informado.");
        }
        produto.setCategoria(categoriaOpt.get());

        if (produto.getEspecificacaoTecnica() != null && produto.getEspecificacaoTecnica().length() > 1000) {
            throw new DadosInvalidosException("A especificação técnica não pode exceder 1000 caracteres.");
        }

        return repository.save(produto);
    }

    public List<Produto> listarProdutos() {
        return repository.findAll();
    }

    public Optional<Produto> buscarProdutoPorId(Long id) {
        return repository.findById(id);
    }

    @Cacheable(cacheNames = CacheConfig.PRODUTOS_LISTA, key = "'all'", sync = true)
    public List<ProdutoResponse> listarProdutosResponse() {
        return repository.findAll().stream().map(ProdutoService::toResponse).collect(Collectors.toList());
    }

    @Cacheable(cacheNames = CacheConfig.PRODUTOS, key = "#id", unless = "#result == null")
    public Optional<ProdutoResponse> buscarProdutoResponsePorId(Long id) {
        return repository.findById(id).map(ProdutoService::toResponse);
    }

    public static ProdutoResponse toResponse(Produto p) {
        return new ProdutoResponse(
                p.getId(),
                p.getNome(),
                p.getDescricao(),
                p.getPreco(),
                p.getQuantidadeEstoque(),
                p.getEspecificacaoTecnica(),
                p.getCategoria() != null ? p.getCategoria().getId() : null,
                p.getCategoria() != null ? p.getCategoria().getNome() : null,
                p.getImagemUrl()
        );
    }

    @CacheEvict(cacheNames = {CacheConfig.PRODUTOS, CacheConfig.PRODUTOS_LISTA}, allEntries = true)
    public Produto atualizar(Long id, Produto produtoAtualizado) {
        Produto produtoBanco = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto não encontrado."));

        if (!produtoBanco.getNome().equals(produtoAtualizado.getNome())
                && repository.existsByNome(produtoAtualizado.getNome())) {
            throw new DadosInvalidosException("Já existe outro produto cadastrado com esse nome.");
        }

        produtoBanco.setNome(produtoAtualizado.getNome());
        produtoBanco.setDescricao(produtoAtualizado.getDescricao());
        produtoBanco.setPreco(produtoAtualizado.getPreco());
        produtoBanco.setQuantidadeEstoque(produtoAtualizado.getQuantidadeEstoque());
        produtoBanco.setEspecificacaoTecnica(produtoAtualizado.getEspecificacaoTecnica());
        // Sem imagem nova, preserva a existente (o front não reenvia a URL ao editar)
        if (produtoAtualizado.getImagemUrl() != null && !produtoAtualizado.getImagemUrl().isBlank()) {
            produtoBanco.setImagemUrl(produtoAtualizado.getImagemUrl());
        }
        produtoBanco.setCategoria(produtoAtualizado.getCategoria());

        return repository.save(produtoBanco);
    }

    @CacheEvict(cacheNames = {CacheConfig.PRODUTOS, CacheConfig.PRODUTOS_LISTA}, allEntries = true)
    public boolean excluir(Long id) {
        if (repository.existsById(id)) {
            repository.deleteById(id);
            return true;
        }
        return false;
    }

    public Categoria buscarCategoriaPorId(Long categoriaId) {
        return categoriaRepository.findById(categoriaId).orElse(null);
    }

    public String salvarArquivoLocal(MultipartFile file) {
        return fileUploadService.salvar(file, "http://localhost:8080");
    }
}