package com.kahvi.salon.mapper;

import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.*;
import org.springframework.stereotype.Component;

@Component
public class CatalogMapper {
    public ServiceResponse toResponse(SalonService s) {
        return new ServiceResponse(s.getId(), s.getCategory().getId(), s.getCategory().getName(), s.getName(), s.getDescription(),
                s.getPrice(), s.getDurationMinutes(), s.getImageUrl(), s.isActive(), s.getSortOrder());
    }

    public CategoryResponse toResponse(ServiceCategory c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getDescription(), c.getSortOrder());
    }

    public StaffResponse toResponse(Staff s) {
        return new StaffResponse(s.getId(), s.getFullName(), s.getSpecialization(), s.getPhotoUrl(), s.isActive(),
                s.getAvailability().stream()
                        .sorted(java.util.Comparator.comparingInt(StaffAvailability::getDayOfWeek))
                        .map(a -> new TimeWindowDto(a.getDayOfWeek(), a.getStartTime(), a.getEndTime())).toList(),
                s.getBreaks().stream()
                        .sorted(java.util.Comparator.comparingInt(StaffBreak::getDayOfWeek).thenComparing(StaffBreak::getStartTime))
                        .map(b -> new BreakDto(b.getDayOfWeek(), b.getStartTime(), b.getEndTime(), b.getLabel())).toList());
    }

    public GalleryPhotoResponse toResponse(GalleryPhoto p) {
        return new GalleryPhotoResponse(p.getId(), p.getCategory(), p.getTitle(), p.getImageUrl(), p.getSortOrder());
    }
}
