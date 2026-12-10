package cn.codesentinel.gitrepo;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TrackedRepositoryRepository
        extends JpaRepository<TrackedRepository, Long> {

    Optional<TrackedRepository> findByOwnerAndRepo(String owner, String repo);
}
