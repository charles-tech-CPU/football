package com.charles.footresults.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TeamCreateDto(@NotBlank @Size(max = 150) String name, String country) {}
