package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.SalonService;
import com.kahvi.salon.entity.ServiceCategory;
import com.kahvi.salon.exception.ConflictException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.CatalogMapper;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.SalonServiceRepository;
import com.kahvi.salon.repository.ServiceCategoryRepository;
import com.kahvi.salon.service.CatalogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CatalogServiceImpl implements CatalogService {

    private final SalonServiceRepository services;
    private final ServiceCategoryRepository categories;
    private final AppointmentRepository appointments;
    private final CatalogMapper mapper;

    public CatalogServiceImpl(SalonServiceRepository services, ServiceCategoryRepository categories,
                              AppointmentRepository appointments, CatalogMapper mapper) {
        this.services = services;
        this.categories = categories;
        this.appointments = appointments;
        this.mapper = mapper;
    }

    @Override
    public List<ServiceResponse> listActiveServices() {
        return services.findByActiveTrueOrderByCategory_SortOrderAscSortOrderAscNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    public ServiceResponse getActiveService(UUID id) {
        return services.findById(id).filter(SalonService::isActive).map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("Service not found"));
    }

    @Override
    public List<ServiceResponse> listAllServices() {
        return services.findAllByOrderByCategory_SortOrderAscSortOrderAscNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override @Transactional
    public ServiceResponse createService(ServiceRequest r) {
        if (services.existsByNameIgnoreCase(r.name())) throw new ConflictException("A service with that name already exists");
        SalonService s = new SalonService();
        apply(s, r);
        return mapper.toResponse(services.save(s));
    }

    @Override @Transactional
    public ServiceResponse updateService(UUID id, ServiceRequest r) {
        SalonService s = services.findById(id).orElseThrow(() -> new NotFoundException("Service not found"));
        if (services.existsByNameIgnoreCaseAndIdNot(r.name(), id)) throw new ConflictException("A service with that name already exists");
        apply(s, r);
        return mapper.toResponse(services.save(s));
    }

    private void apply(SalonService s, ServiceRequest r) {
        s.setCategory(categories.findById(r.categoryId()).orElseThrow(() -> new NotFoundException("Category not found")));
        s.setName(r.name().trim());
        s.setDescription(r.description());
        s.setPrice(r.price());
        s.setDurationMinutes(r.durationMinutes());
        s.setImageUrl(r.imageUrl() == null || r.imageUrl().isBlank() ? null : r.imageUrl());
        s.setActive(r.active());
        s.setSortOrder(r.sortOrder());
    }

    @Override @Transactional
    public void deleteService(UUID id) {
        if (!services.existsById(id)) throw new NotFoundException("Service not found");
        if (appointments.existsByServiceId(id)) {
            throw new ConflictException("This service has appointments and cannot be deleted. Deactivate it instead.");
        }
        services.deleteById(id);
    }

    @Override
    public List<CategoryResponse> listCategories() {
        return categories.findAllByOrderBySortOrderAscNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override @Transactional
    public CategoryResponse createCategory(CategoryRequest r) {
        if (categories.existsByNameIgnoreCase(r.name())) throw new ConflictException("A category with that name already exists");
        ServiceCategory c = new ServiceCategory();
        c.setName(r.name().trim());
        c.setDescription(r.description());
        c.setSortOrder(r.sortOrder());
        return mapper.toResponse(categories.save(c));
    }

    @Override @Transactional
    public CategoryResponse updateCategory(UUID id, CategoryRequest r) {
        ServiceCategory c = categories.findById(id).orElseThrow(() -> new NotFoundException("Category not found"));
        if (!c.getName().equalsIgnoreCase(r.name().trim()) && categories.existsByNameIgnoreCase(r.name())) {
            throw new ConflictException("A category with that name already exists");
        }
        c.setName(r.name().trim());
        c.setDescription(r.description());
        c.setSortOrder(r.sortOrder());
        return mapper.toResponse(categories.save(c));
    }

    @Override @Transactional
    public void deleteCategory(UUID id) {
        if (!categories.existsById(id)) throw new NotFoundException("Category not found");
        if (services.existsByCategoryId(id)) throw new ConflictException("Move or delete this category's services first");
        categories.deleteById(id);
    }
}
