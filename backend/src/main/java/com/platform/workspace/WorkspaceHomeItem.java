package com.platform.workspace;

import java.util.UUID;

public record WorkspaceHomeItem(
		UUID tableId,
		String tableLabel,
		UUID recordId,
		String number,
		String shortDescription,
		String state
) {
}
