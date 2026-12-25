package com.paymatch.ar.repository;

import com.paymatch.ar.dto.LookupValueResponse;
import java.util.List;
import java.util.Optional;

public interface LookupRepository {

    List<LookupValueResponse> findAll();

    List<LookupValueResponse> findActiveByType(String lookupType);

    Optional<LookupValueResponse> findByTypeAndCode(String lookupType, String lookupCode);

    LookupValueResponse save(String lookupType, String lookupCode, String lookupLabel, int sortOrder);

    void updateActive(Long lookupId, boolean active);
}
