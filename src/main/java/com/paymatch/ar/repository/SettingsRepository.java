package com.paymatch.ar.repository;

import java.util.Map;

public interface SettingsRepository {

    Map<String, String> findAll();

    void upsert(String key, String value, Long updatedBy);
}
