package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogItemSetsRequest(List<UUID> setIds) {
}
