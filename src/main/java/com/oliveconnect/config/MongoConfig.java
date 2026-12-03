package com.oliveconnect.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;

/**
 * Spring Boot auto-configures MongoTemplate but does NOT auto-register a
 * MongoTransactionManager -- without this bean, @Transactional on a Service
 * method is silently ignored (no error, just no transaction; writes still
 * happen, just not atomically together). This bean is what lets
 * DemandeInscriptionService#accepter wrap two document writes
 * (DemandeInscription + the new Agriculteur) so that either both land or
 * neither does.
 *
 * Requires MongoDB to run as a replica set (see docker-compose.yml and the
 * fix/01-mongo-replica-set branch) -- against a plain standalone instance, a
 * @Transactional method throws at runtime ("Transaction numbers are only
 * allowed on a replica set member or mongos") instead of doing anything
 * useful. This is the first code in the project that actually needs that.
 */
@Configuration
public class MongoConfig {

    @Bean
    MongoTransactionManager transactionManager(MongoDatabaseFactory dbFactory) {
        return new MongoTransactionManager(dbFactory);
    }
}
