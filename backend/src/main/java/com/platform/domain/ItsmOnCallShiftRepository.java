package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ItsmOnCallShiftRepository extends JpaRepository<ItsmOnCallShift, UUID> {
	List<ItsmOnCallShift> findByInstanceIdOrderByTeamNameAsc(UUID instanceId);
}
