package com.platform.hr;

import com.platform.domain.CustomerInstance;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class HrsdInstaller {

	private final HrServiceRepository serviceRepository;
	private final HrCaseCounterRepository counterRepository;
	private final PlatformGroupRepository groupRepository;

	public HrsdInstaller(
			HrServiceRepository serviceRepository,
			HrCaseCounterRepository counterRepository,
			PlatformGroupRepository groupRepository
	) {
		this.serviceRepository = serviceRepository;
		this.counterRepository = counterRepository;
		this.groupRepository = groupRepository;
	}

	@Transactional
	public void provision(CustomerInstance instance) {
		ensureGroup(instance, "HR General");
		ensureGroup(instance, "HR Payroll");
		ensureGroup(instance, "HR Employee Relations");
		if (counterRepository.findById(instance.getId()).isEmpty()) {
			HrCaseCounter counter = new HrCaseCounter();
			counter.setInstanceId(instance.getId());
			counter.setNextNumber(1001);
			counterRepository.save(counter);
		}
		ensureService(instance, "employment_verification", "Employment verification letter",
				"Ask HR for a letter that confirms your employment.", "GENERAL", false);
		ensureService(instance, "payroll_question", "Payroll question",
				"Ask a question about pay, tax, or a payslip.", "PAYROLL", false);
		ensureService(instance, "personal_data_change", "Personal data change",
				"Ask HR to update your personal details.", "GENERAL", false);
		ensureService(instance, "employee_relations", "Employee relations concern",
				"Raise a confidential concern with employee relations.", "EMPLOYEE_RELATIONS", true);
	}

	private void ensureGroup(CustomerInstance instance, String name) {
		if (groupRepository.findByInstanceIdAndNameIgnoreCase(instance.getId(), name).isPresent()) {
			return;
		}
		PlatformGroup group = new PlatformGroup();
		group.setId(UUID.randomUUID());
		group.setInstance(instance);
		group.setName(name);
		group.setCreatedAt(Instant.now());
		groupRepository.save(group);
	}

	private void ensureService(
			CustomerInstance instance,
			String code,
			String name,
			String description,
			String center,
			boolean restricted
	) {
		if (serviceRepository.findByInstanceIdAndCode(instance.getId(), code).isPresent()) {
			return;
		}
		HrService service = new HrService();
		service.setId(UUID.randomUUID());
		service.setInstance(instance);
		service.setCode(code);
		service.setName(name);
		service.setDescription(description);
		service.setCenter(center);
		service.setRestricted(restricted);
		serviceRepository.save(service);
	}

}
