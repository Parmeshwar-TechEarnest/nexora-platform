package com.platform.directory;

import java.util.List;

public record UpdateGroupRequest(List<String> members, List<String> roles) {
}
