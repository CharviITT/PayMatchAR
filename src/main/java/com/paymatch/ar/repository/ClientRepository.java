package com.paymatch.ar.repository;

import com.paymatch.ar.model.Client;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Client} profiles.
 */
public interface ClientRepository {

    Client save(Client client);

    Optional<Client> findById(Long clientId);

    Optional<Client> findByCode(String clientCode);

    List<Client> findAll();

    void updateOnAccountCredit(Long clientId, BigDecimal newBalance);
}
