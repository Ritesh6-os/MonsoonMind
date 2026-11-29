package com.monsoonmind.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.Location;

public interface LocationRepository extends JpaRepository<Location, Long> {}