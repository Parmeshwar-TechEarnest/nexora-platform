package com.platform.catalog;

import java.util.List;

public record SaveListFilterRequest(String name, List<FilterCondition> conditions) {
}
