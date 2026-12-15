package com.platform.journeys;

import java.util.List;

public record SaveJourneyStepsRequest(List<JourneyStepWriteRequest> steps) {
}
