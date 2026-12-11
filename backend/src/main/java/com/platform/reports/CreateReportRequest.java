package com.platform.reports;

import com.platform.conditions.Condition;

import java.util.List;
import java.util.UUID;

public record CreateReportRequest(String name, UUID tableId, List<Condition> conditions) {
}
