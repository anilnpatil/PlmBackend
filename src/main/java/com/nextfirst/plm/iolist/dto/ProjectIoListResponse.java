package com.nextfirst.plm.iolist.dto;

import java.time.Instant;
import java.util.List;

public record ProjectIoListResponse(List<List<String>> cells, Instant updatedAt) {}
