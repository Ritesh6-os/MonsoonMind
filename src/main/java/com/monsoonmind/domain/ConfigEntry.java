package com.monsoonmind.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "config")
public class ConfigEntry {
    @Id
    @Column(name = "config_key", length = 60)
    private String key;
    @Column(name = "config_value", nullable = false, length = 100)
    private String value;

    public ConfigEntry() {}
    public ConfigEntry(String key, String value) { this.key = key; this.value = value; }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
}