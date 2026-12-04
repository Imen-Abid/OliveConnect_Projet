package com.oliveconnect.config;

import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.stereotype.Component;

/**
 * Creates the unique index on Tracteur.immatriculation that @Indexed can't
 * express (see Tracteur): unique only among documents whose immatriculation
 * is a string, i.e. actual tractors. Bennes, ouvriers and équipements, which
 * share the "ressources" collection and have no plate, aren't in the index.
 *
 * Also repairs databases created before this fix (including anyone who
 * restored the old seed dump): an older index of the same name that applies
 * to every document is dropped first, since MongoDB can't change an existing
 * index's options in place. Idempotent: does nothing once the index is right.
 */
@Slf4j
@Component
@Order(0)
public class RessourceIndexInitializer implements ApplicationRunner {

    static final String COLLECTION = "ressources";
    static final String NOM_INDEX = "immatriculation";

    private final MongoTemplate mongoTemplate;

    public RessourceIndexInitializer(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        IndexOperations index = mongoTemplate.indexOps(COLLECTION);
        index.getIndexInfo().stream()
                .filter(i -> NOM_INDEX.equals(i.getName()))
                .filter(i -> i.getPartialFilterExpression() == null)
                .findFirst()
                .ifPresent(ancien -> {
                    index.dropIndex(NOM_INDEX);
                    log.warn("Ancien index unique '{}.{}' (appliqué à toutes les ressources) supprimé : il refusait une 2e ressource sans immatriculation.",
                            COLLECTION, NOM_INDEX);
                });

        index.ensureIndex(new Index()
                .on("immatriculation", Sort.Direction.ASC)
                .named(NOM_INDEX)
                .unique()
                .partial(PartialIndexFilter.of(new Document("immatriculation", new Document("$type", "string")))));
    }
}
