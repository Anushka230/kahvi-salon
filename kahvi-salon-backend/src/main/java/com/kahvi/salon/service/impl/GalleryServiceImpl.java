package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.GalleryPhotoRequest;
import com.kahvi.salon.dto.GalleryPhotoResponse;
import com.kahvi.salon.entity.GalleryCategory;
import com.kahvi.salon.entity.GalleryPhoto;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.CatalogMapper;
import com.kahvi.salon.repository.GalleryPhotoRepository;
import com.kahvi.salon.service.GalleryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class GalleryServiceImpl implements GalleryService {

    private final GalleryPhotoRepository repo;
    private final CatalogMapper mapper;

    public GalleryServiceImpl(GalleryPhotoRepository repo, CatalogMapper mapper) {
        this.repo = repo;
        this.mapper = mapper;
    }

    @Override
    public List<GalleryPhotoResponse> list(GalleryCategory category) {
        return (category == null ? repo.findAllByOrderBySortOrderAscCreatedAtDesc()
                : repo.findByCategoryOrderBySortOrderAscCreatedAtDesc(category)).stream().map(mapper::toResponse).toList();
    }

    @Override @Transactional
    public GalleryPhotoResponse create(GalleryPhotoRequest r) {
        GalleryPhoto p = new GalleryPhoto();
        apply(p, r);
        return mapper.toResponse(repo.save(p));
    }

    @Override @Transactional
    public GalleryPhotoResponse update(UUID id, GalleryPhotoRequest r) {
        GalleryPhoto p = repo.findById(id).orElseThrow(() -> new NotFoundException("Photo not found"));
        apply(p, r);
        return mapper.toResponse(repo.save(p));
    }

    private void apply(GalleryPhoto p, GalleryPhotoRequest r) {
        p.setCategory(r.category());
        p.setTitle(r.title());
        p.setImageUrl(r.imageUrl());
        p.setSortOrder(r.sortOrder());
    }

    @Override @Transactional
    public void delete(UUID id) {
        if (!repo.existsById(id)) throw new NotFoundException("Photo not found");
        repo.deleteById(id);
    }
}
