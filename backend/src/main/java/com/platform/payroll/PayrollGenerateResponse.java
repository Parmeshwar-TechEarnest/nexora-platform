package com.platform.payroll;

import java.util.List;
import java.util.UUID;

public record PayrollGenerateResponse(
		UUID periodId,
		int created,
		int skipped,
		List<UUID> payslipIds
) {
}
