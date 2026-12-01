package com.lshzzz.mato.repository;

import com.lshzzz.mato.model.v2.V2MapSummary;
import com.lshzzz.mato.model.v2.persistence.V2MapEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface V2MapEntityRepository extends JpaRepository<V2MapEntity, Long> {

    @Query("""
        select new com.lshzzz.mato.model.v2.V2MapSummary(
            m.id, m.name, size(m.songs), m.difficulty, m.visibility
        )
        from V2MapEntity m
        where m.createdBy = :createdBy
        order by m.id
        """)
    List<V2MapSummary> findSummariesByCreatedBy(@Param("createdBy") String createdBy);

    Optional<V2MapEntity> findByIdAndCreatedBy(long id, String createdBy);
}
