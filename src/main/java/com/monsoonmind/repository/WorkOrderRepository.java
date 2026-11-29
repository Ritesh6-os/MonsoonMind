package com.monsoonmind.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.WorkOrder;
import com.monsoonmind.domain.WorkOrderStatus;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {
    List<WorkOrder> findAllByOrderByPriorityDesc();
    boolean existsByLocationIdAndStatusIn(Long locationId, Collection<WorkOrderStatus> statuses);
}