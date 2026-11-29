package com.monsoonmind.web;

import java.time.Instant;

import com.monsoonmind.domain.WorkOrderStatus;

public record WorkOrderResponse(
        Long id,
        Long locationId,
        String locationName,
        String title,
        double priority,
        WorkOrderStatus status,
        Instant createdAt,
        Instant completedAt,
        Double riskBefore,
        Double riskAfter) {}