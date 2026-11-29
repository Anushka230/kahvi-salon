package com.kahvi.salon.service;

import com.kahvi.salon.dto.*;

import java.util.List;
import java.util.UUID;

public interface CatalogService {
    List<ServiceResponse> listActiveServices();
    ServiceResponse getActiveService(UUID id);
    List<ServiceResponse> listAllServices();
    ServiceResponse createService(ServiceRequest request);
    ServiceResponse updateService(UUID id, ServiceRequest request);
    void deleteService(UUID id);

    List<CategoryResponse> listCategories();
    CategoryResponse createCategory(CategoryRequest request);
    CategoryResponse updateCategory(UUID id, CategoryRequest request);
    void deleteCategory(UUID id);
}
