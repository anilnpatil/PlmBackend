package com.nextfirst.plm.iolist.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;

public record ProjectIoListRequest(@NotNull List<List<String>> cells) {}
