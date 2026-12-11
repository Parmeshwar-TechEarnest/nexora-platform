package com.platform.integration;

import java.util.List;

public record OutboundMessage(String number, String table, List<OutboundChange> changes) {
}
