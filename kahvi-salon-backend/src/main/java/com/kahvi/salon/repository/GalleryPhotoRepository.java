package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface GalleryPhotoRepository extends JpaRepository<GalleryPhoto, UUID> {

    List<GalleryPhoto> findAllByOrderBySortOrderAscCreatedAtDesc();
    List<GalleryPhoto> findByCategoryOrderBySortOrderAscCreatedAtDesc(GalleryCategory category);
}
