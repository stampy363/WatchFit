package com.example.watchfit.api.dto;

public record AuthResponse(
    String accessToken,
    String tokenType,
    long expiresIn,
    Long userId,
    String profileId,
    String displayName,
    String email
) {}
