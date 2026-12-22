package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DashboardWidgetRepository extends JpaRepository<DashboardWidget, UUID> {

	List<DashboardWidget> findByDashboardIdOrderByPositionAscCreatedAtAsc(UUID dashboardId);

	Optional<DashboardWidget> findByIdAndDashboardId(UUID id, UUID dashboardId);
}
