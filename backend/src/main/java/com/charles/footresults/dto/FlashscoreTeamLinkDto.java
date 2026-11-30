package com.charles.footresults.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Association a la main d'un club FlashScore non reconnu a un club de l'appli. */
public record FlashscoreTeamLinkDto(
        @NotBlank String flashscoreId,
        @NotBlank String flashscoreName,
        @NotNull Long teamId) {}
