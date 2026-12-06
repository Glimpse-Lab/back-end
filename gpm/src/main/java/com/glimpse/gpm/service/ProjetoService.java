package com.glimpse.gpm.service;

import com.glimpse.gpm.config.CacheConfig;
import com.glimpse.gpm.dto.projeto.ProjetoResponse;
import com.glimpse.gpm.entity.Categoria;
import com.glimpse.gpm.entity.GaleriaPortfolio;
import com.glimpse.gpm.exception.RecursoNaoEncontradoException;
import com.glimpse.gpm.repository.CategoriaRepository;
import com.glimpse.gpm.repository.ProjetoRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ProjetoService {

    private final ProjetoRepository repository;
    private final CategoriaRepository categoriaRepository;
    private final FileUploadService fileUploadService;

    public ProjetoService(ProjetoRepository repository,
                          CategoriaRepository categoriaRepository,
                          FileUploadService fileUploadService) {
        this.repository = repository;
        this.categoriaRepository = categoriaRepository;
        this.fileUploadService = fileUploadService;
    }

    @CacheEvict(cacheNames = {CacheConfig.PROJETOS, CacheConfig.PROJETOS_LISTA}, allEntries = true)
    public GaleriaPortfolio salvar(GaleriaPortfolio projeto) {
        projeto.setDataCriacao(LocalDateTime.now());
        projeto.setDataAtualizacao(LocalDateTime.now());

        if (projeto.getCategoria() != null && projeto.getCategoria().getId() != null) {
            var catOpt = categoriaRepository.findById(projeto.getCategoria().getId());
            if (catOpt.isPresent()) {
                projeto.setCategoria(catOpt.get());
            } else {
                throw new RuntimeException("Categoria não encontrada para o ID: " + projeto.getCategoria().getId());
            }
        }
        return repository.save(projeto);
    }

    public List<GaleriaPortfolio> listarProjetos() {
        return repository.findAll();
    }

    public Optional<GaleriaPortfolio> buscarProjetoPorId(Long id) {
        return repository.findById(id);
    }

    @Cacheable(cacheNames = CacheConfig.PROJETOS_LISTA, key = "'all'", sync = true)
    public List<ProjetoResponse> listarProjetosResponse() {
        return repository.findAll().stream().map(ProjetoService::toResponse).collect(Collectors.toList());
    }

    @Cacheable(cacheNames = CacheConfig.PROJETOS, key = "#id", unless = "#result == null")
    public Optional<ProjetoResponse> buscarProjetoResponsePorId(Long id) {
        return repository.findById(id).map(ProjetoService::toResponse);
    }

    public static ProjetoResponse toResponse(GaleriaPortfolio p) {
        return new ProjetoResponse(
                p.getId(),
                p.getTitulo(),
                p.getDescricao(),
                p.getLocalizacao(),
                p.getImagensUrls(),
                p.getMateriaisUtilizados(),
                p.getCategoria(),
                p.getDataProjeto(),
                p.getDataCriacao(),
                p.getDataAtualizacao()
        );
    }

    @CacheEvict(cacheNames = {CacheConfig.PROJETOS, CacheConfig.PROJETOS_LISTA}, allEntries = true)
    public GaleriaPortfolio atualizar(Long id, GaleriaPortfolio projetoAtualizado) {
        GaleriaPortfolio projetoBanco = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Projeto não encontrado."));

        projetoBanco.setTitulo(projetoAtualizado.getTitulo());
        projetoBanco.setDescricao(projetoAtualizado.getDescricao());
        projetoBanco.setLocalizacao(projetoAtualizado.getLocalizacao());
        // Sem imagem nova, preserva a existente (o front não reenvia a URL ao editar)
        if (projetoAtualizado.getImagensUrls() != null && !projetoAtualizado.getImagensUrls().isBlank()) {
            projetoBanco.setImagensUrls(projetoAtualizado.getImagensUrls());
        }

        if (projetoAtualizado.getCategoria() != null && projetoAtualizado.getCategoria().getId() != null) {
            categoriaRepository.findById(projetoAtualizado.getCategoria().getId())
                    .ifPresent(projetoBanco::setCategoria);
        } else {
            projetoBanco.setCategoria(null);
        }

        projetoBanco.setDataProjeto(projetoAtualizado.getDataProjeto());
        projetoBanco.setDataAtualizacao(LocalDateTime.now());

        return repository.save(projetoBanco);
    }

    @CacheEvict(cacheNames = {CacheConfig.PROJETOS, CacheConfig.PROJETOS_LISTA}, allEntries = true)
    public boolean excluir(Long id) {
        if (repository.existsById(id)) {
            repository.deleteById(id);
            return true;
        }
        return false;
    }

    public String salvarArquivoLocal(MultipartFile file) {
        return fileUploadService.salvar(file, "http://localhost:8080");
    }
}