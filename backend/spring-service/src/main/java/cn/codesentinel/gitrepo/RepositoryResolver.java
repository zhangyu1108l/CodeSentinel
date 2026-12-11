package cn.codesentinel.gitrepo;

import cn.codesentinel.persistence.UniqueKeyViolationClassifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Find-or-create for the minimal repository registry (Phase 12.2 §7.4).
 *
 * <p>Repository identity is decided by the database, not by Java string
 * equality: the unique key uses the case-insensitive
 * {@code utf8mb4_0900_ai_ci} collation, so {@code Owner/Repo} and
 * {@code owner/repo} resolve to the same row. A concurrent insert is
 * recovered by re-reading after a verified unique-key violation.
 */
@Service
public class RepositoryResolver {

    private static final Logger log =
            LoggerFactory.getLogger(RepositoryResolver.class);

    private final TrackedRepositoryRepository repository;

    public RepositoryResolver(TrackedRepositoryRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public TrackedRepository resolve(String owner, String repo) {
        String normalizedOwner = requireText(owner, "owner");
        String normalizedRepo = requireText(repo, "repo");
        TrackedRepository existing = repository
                .findByOwnerAndRepo(normalizedOwner, normalizedRepo)
                .orElse(null);
        if (existing != null) {
            return existing;
        }
        try {
            TrackedRepository saved = repository.saveAndFlush(
                    new TrackedRepository(normalizedOwner, normalizedRepo));
            log.info("Registered repository {}/{} id={}",
                    normalizedOwner, normalizedRepo, saved.getId());
            return saved;
        } catch (DataIntegrityViolationException error) {
            if (!UniqueKeyViolationClassifier.isUniqueKeyViolation(error)) {
                throw error;
            }
            return repository
                    .findByOwnerAndRepo(normalizedOwner, normalizedRepo)
                    .orElseThrow(() -> error);
        }
    }

    public TrackedRepository find(String owner, String repo) {
        return repository.findByOwnerAndRepo(owner, repo).orElse(null);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }
}
