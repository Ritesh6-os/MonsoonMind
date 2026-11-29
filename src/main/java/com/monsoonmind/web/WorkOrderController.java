package com.monsoonmind.web;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.monsoonmind.domain.WorkOrderStatus;
import com.monsoonmind.service.WorkOrderService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/workorders")
@PreAuthorize("hasAnyRole('OFFICIAL','ADMIN')")
public class WorkOrderController {

    public record StatusRequest(@NotNull(message = "Status is required.") WorkOrderStatus status) {}

    private final WorkOrderService service;

    public WorkOrderController(WorkOrderService service) {
        this.service = service;
    }

    @GetMapping
    public List<WorkOrderResponse> list() {
        return service.list();
    }

    @PatchMapping("/{id}/status")
    public WorkOrderResponse setStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest body) {
        return service.setStatus(id, body.status());
    }
}