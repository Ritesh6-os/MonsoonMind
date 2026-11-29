package com.monsoonmind.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.ConfigEntry;

public interface ConfigRepository extends JpaRepository<ConfigEntry, String> {}