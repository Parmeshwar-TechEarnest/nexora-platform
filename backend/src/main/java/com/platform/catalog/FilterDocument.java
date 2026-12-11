package com.platform.catalog;

import java.util.List;

public record FilterDocument(List<FilterCondition> conditions) {
}
