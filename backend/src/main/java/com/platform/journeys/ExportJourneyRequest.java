package com.platform.journeys;

import java.util.UUID;

public record ExportJourneyRequest(UUID updateSetId, String name) {
}
