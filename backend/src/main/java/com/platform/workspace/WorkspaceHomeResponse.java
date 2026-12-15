package com.platform.workspace;

import java.util.List;

public record WorkspaceHomeResponse(
		String persona,
		List<WorkspaceHomeItem> myWork,
		int myWorkCount,
		List<WorkspaceHomeItem> myRequests,
		int myRequestsCount,
		List<WorkspaceHomeItem> unassigned,
		int unassignedCount,
		List<WorkspaceHomeApproval> pendingApprovals,
		int pendingApprovalCount,
		List<WorkspaceHomeNotice> recentNotifications,
		int notificationCount
) {
}
