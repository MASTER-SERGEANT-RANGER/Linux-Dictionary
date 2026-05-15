package com.dictionary.app.service;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * WordNet enrichment service — stub implementation.
 *
 * JWI (Java WordNet Interface) is not available on Maven Central.
 * To enable this service later:
 *   1. Download the JWI jar from: https://projects.csail.mit.edu/jwi/
 *   2. Install it locally:
 *        mvn install:install-file \
 *          -Dfile=jwi-2.4.0.jar \
 *          -DgroupId=edu.mit \
 *          -DartifactId=jwi \
 *          -Dversion=2.4.0 \
 *          -Dpackaging=jar
 *   3. Add the dependency back to pom.xml
 *   4. Replace this file with the full JWI implementation
 *
 * Until then, the Free Dictionary API (DictionaryAPI.java) handles
 * all definitions and synonyms — this stub never blocks the build.
 */
public class WordNetService {

    private static final Logger LOGGER = Logger.getLogger(WordNetService.class.getName());

    private final boolean available = false;

    public WordNetService() {
        LOGGER.info("WordNetService: running as stub — JWI not yet installed.");
    }

    public WordNetService(String wordNetDictPath) {
        LOGGER.info("WordNetService: running as stub — JWI not yet installed.");
    }

    /**
     * Returns an empty list until JWI is installed.
     */
    public List<String> getSynonyms(String wordText) {
        return new ArrayList<>();
    }

    /**
     * Returns an empty list until JWI is installed.
     */
    public List<String> getDefinitions(String wordText) {
        return new ArrayList<>();
    }

    public boolean isAvailable() {
        return available;
    }

    public void close() {
        // nothing to close
    }
}