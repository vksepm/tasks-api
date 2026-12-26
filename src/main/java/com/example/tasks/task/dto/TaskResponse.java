package com.example.tasks.task.dto;

import java.time.Instant;
import java.util.UUID;

public record TaskResponse(UUID id, String title, Instant completedAt) {
}
