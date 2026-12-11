package com.platform.catalog;

import java.util.List;

public record UiPolicyDocument(List<UiPolicyCondition> conditions) {
}
