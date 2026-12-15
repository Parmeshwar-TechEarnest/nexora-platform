package com.platform.payroll;

import com.platform.applications.ModuleAccess;
import com.platform.auth.PlatformPrincipal;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PayrollService {

	private static final BigDecimal DEMO_GROSS = new BigDecimal("5000.00");
	private static final BigDecimal DEMO_TAX_RATE = new BigDecimal("0.10");

	private final ModuleAccess moduleAccess;
	private final DataTableRepository tableRepository;
	private final RecordService recordService;
	private final PlatformUserRepository userRepository;

	public PayrollService(
			ModuleAccess moduleAccess,
			DataTableRepository tableRepository,
			RecordService recordService,
			PlatformUserRepository userRepository
	) {
		this.moduleAccess = moduleAccess;
		this.tableRepository = tableRepository;
		this.recordService = recordService;
		this.userRepository = userRepository;
	}

	@Transactional
	public PayrollGenerateResponse generate(PlatformPrincipal principal, UUID periodId) {
		moduleAccess.require(principal, "PAYR");
		requireStaff(principal);

		DataTable periods = requirePayrollTable(principal.getInstanceId(), "Pay period");
		DataTable payslips = requirePayrollTable(principal.getInstanceId(), "Payslip");
		DataTable earnings = requirePayrollTable(principal.getInstanceId(), "Earning code");
		DataTable deductions = requirePayrollTable(principal.getInstanceId(), "Deduction code");
		DataTable profiles = requireHrsdTable(principal.getInstanceId(), "Employee profile");

		RecordResponse period = recordService.get(principal, periods.getId(), periodId);
		String periodName = text(period.values().get("name"));
		if (periodName.isBlank()) {
			periodName = "Pay period";
		}

		Amounts amounts = amountsOf(principal, earnings.getId(), deductions.getId());
		Set<String> already = new HashSet<>();
		for (RecordResponse row : recordService.list(principal, payslips.getId())) {
			if (!periodId.toString().equals(text(row.values().get("pay_period")))) {
				continue;
			}
			String person = text(row.values().get("opened_for"));
			if (!person.isBlank()) {
				already.add(person);
			}
		}

		List<UUID> createdIds = new ArrayList<>();
		int skipped = 0;
		for (RecordResponse profile : recordService.list(principal, profiles.getId())) {
			String personId = text(profile.values().get("opened_for"));
			if (personId.isBlank()) {
				skipped++;
				continue;
			}
			if (already.contains(personId)) {
				skipped++;
				continue;
			}
			String job = text(profile.values().get("job"));
			String department = text(profile.values().get("department"));
			String summary = periodName + (job.isBlank() ? "" : " · " + job);
			Map<String, String> values = new HashMap<>();
			values.put("opened_for", personId);
			values.put("short_description", summary);
			values.put("state", "Open");
			values.put("pay_period", periodId.toString());
			values.put("gross_amount", amounts.gross().toPlainString());
			values.put("deduction_amount", amounts.deduction().toPlainString());
			values.put("net_amount", amounts.net().toPlainString());
			values.put("status", "Issued");
			values.put("job", job);
			values.put("department", department);
			RecordResponse created = recordService.create(principal, payslips.getId(), new SaveRecordRequest(values));
			createdIds.add(created.id());
			already.add(personId);
		}

		return new PayrollGenerateResponse(periodId, createdIds.size(), skipped, createdIds);
	}

	@Transactional(readOnly = true)
	public byte[] exportCsv(PlatformPrincipal principal, UUID periodId) {
		moduleAccess.require(principal, "PAYR");
		requireStaff(principal);

		DataTable periods = requirePayrollTable(principal.getInstanceId(), "Pay period");
		DataTable payslips = requirePayrollTable(principal.getInstanceId(), "Payslip");
		RecordResponse period = recordService.get(principal, periods.getId(), periodId);

		StringBuilder csv = new StringBuilder();
		csv.append("number,person_id,person_name,username,job,department,gross_amount,deduction_amount,net_amount,status,short_description\n");
		for (RecordResponse row : recordService.list(principal, payslips.getId())) {
			if (!periodId.toString().equals(text(row.values().get("pay_period")))) {
				continue;
			}
			String personId = text(row.values().get("opened_for"));
			String personName = "";
			String username = "";
			if (!personId.isBlank()) {
				try {
					PlatformUser person = userRepository.findById(UUID.fromString(personId))
							.filter(user -> user.getInstance().getId().equals(principal.getInstanceId()))
							.orElse(null);
					if (person != null) {
						personName = text(person.getDisplayName());
						username = text(person.getUsername());
					}
				} catch (IllegalArgumentException ignored) {
					// leave blank
				}
			}
			csv.append(escape(text(row.values().get("number")))).append(',')
					.append(escape(personId)).append(',')
					.append(escape(personName)).append(',')
					.append(escape(username)).append(',')
					.append(escape(text(row.values().get("job")))).append(',')
					.append(escape(text(row.values().get("department")))).append(',')
					.append(escape(text(row.values().get("gross_amount")))).append(',')
					.append(escape(text(row.values().get("deduction_amount")))).append(',')
					.append(escape(text(row.values().get("net_amount")))).append(',')
					.append(escape(text(row.values().get("status")))).append(',')
					.append(escape(text(row.values().get("short_description"))))
					.append('\n');
		}
		return csv.toString().getBytes(StandardCharsets.UTF_8);
	}

	public String exportFileName(PlatformPrincipal principal, UUID periodId) {
		moduleAccess.require(principal, "PAYR");
		requireStaff(principal);
		DataTable periods = requirePayrollTable(principal.getInstanceId(), "Pay period");
		RecordResponse period = recordService.get(principal, periods.getId(), periodId);
		String name = text(period.values().get("name"));
		if (name.isBlank()) {
			name = "period";
		}
		String safe = name.replaceAll("[^A-Za-z0-9._-]+", "_");
		return "payslips-" + safe + ".csv";
	}

	private Amounts amountsOf(PlatformPrincipal principal, UUID earningTableId, UUID deductionTableId) {
		BigDecimal gross = BigDecimal.ZERO;
		for (RecordResponse row : recordService.list(principal, earningTableId)) {
			if (!"Yes".equalsIgnoreCase(text(row.values().get("enabled")))) {
				continue;
			}
			gross = gross.add(decimal(row.values().get("default_amount")));
		}
		BigDecimal deduction = BigDecimal.ZERO;
		for (RecordResponse row : recordService.list(principal, deductionTableId)) {
			if (!"Yes".equalsIgnoreCase(text(row.values().get("enabled")))) {
				continue;
			}
			deduction = deduction.add(decimal(row.values().get("default_amount")));
		}
		if (gross.compareTo(BigDecimal.ZERO) <= 0) {
			gross = DEMO_GROSS;
		}
		if (deduction.compareTo(BigDecimal.ZERO) <= 0) {
			deduction = gross.multiply(DEMO_TAX_RATE).setScale(2, RoundingMode.HALF_UP);
		}
		if (deduction.compareTo(gross) > 0) {
			deduction = gross;
		}
		BigDecimal net = gross.subtract(deduction).setScale(2, RoundingMode.HALF_UP);
		return new Amounts(
				gross.setScale(2, RoundingMode.HALF_UP),
				deduction.setScale(2, RoundingMode.HALF_UP),
				net
		);
	}

	private DataTable requirePayrollTable(UUID instanceId, String label) {
		return tableRepository.findForInstance(instanceId).stream()
				.filter(table -> label.equals(table.getLabel())
						&& table.getApplication() != null
						&& "Payroll engine".equals(table.getApplication().getName()))
				.findFirst()
				.orElseThrow(() -> new ResponseStatusException(
						HttpStatus.BAD_REQUEST,
						"Upgrade Payroll engine for " + label
				));
	}

	private DataTable requireHrsdTable(UUID instanceId, String label) {
		return tableRepository.findForInstance(instanceId).stream()
				.filter(table -> label.equals(table.getLabel())
						&& table.getApplication() != null
						&& "HR Service Delivery".equals(table.getApplication().getName()))
				.findFirst()
				.orElseThrow(() -> new ResponseStatusException(
						HttpStatus.BAD_REQUEST,
						"Install HR Service Delivery first (employee profiles)"
				));
	}

	private void requireStaff(PlatformPrincipal principal) {
		if (principal.getRoles() != null
				&& (principal.getRoles().contains("ADMIN") || principal.getRoles().contains("HR_AGENT"))) {
			return;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR staff can run payroll for a period");
	}

	private static String escape(String value) {
		String raw = value == null ? "" : value;
		if (raw.indexOf(',') >= 0 || raw.indexOf('"') >= 0 || raw.indexOf('\n') >= 0 || raw.indexOf('\r') >= 0) {
			return '"' + raw.replace("\"", "\"\"") + '"';
		}
		return raw;
	}

	private static BigDecimal decimal(String raw) {
		if (raw == null || raw.isBlank()) {
			return BigDecimal.ZERO;
		}
		try {
			return new BigDecimal(raw.trim());
		} catch (NumberFormatException exception) {
			return BigDecimal.ZERO;
		}
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

	private record Amounts(BigDecimal gross, BigDecimal deduction, BigDecimal net) {
	}

}
