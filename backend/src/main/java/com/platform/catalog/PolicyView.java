package com.platform.catalog;

import java.util.Set;

public record PolicyView(Set<String> hidden, Set<String> required, Set<String> readOnly) {
}
