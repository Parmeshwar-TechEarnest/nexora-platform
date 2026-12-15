package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogOrderGuideItemRepository extends JpaRepository<CatalogOrderGuideItem, CatalogOrderGuideItem.Key> {

	List<CatalogOrderGuideItem> findByGuideIdOrderByPositionAsc(UUID guideId);

	void deleteByGuideId(UUID guideId);

}
