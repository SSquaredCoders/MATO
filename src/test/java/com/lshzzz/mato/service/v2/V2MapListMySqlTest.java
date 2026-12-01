package com.lshzzz.mato.service.v2;

import static org.assertj.core.api.Assertions.assertThat;

import com.lshzzz.mato.model.v2.V2MapSongDefinition;
import com.lshzzz.mato.model.v2.V2MapSummary;
import com.lshzzz.mato.model.v2.persistence.V2MapEntity;
import com.lshzzz.mato.repository.V2MapEntityRepository;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@Tag("mysql")
@SpringBootTest(
    classes = V2ServiceTestApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.datasource.url=jdbc:tc:mysql:8.0.44:///map_list",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.jpa.properties.hibernate.generate_statistics=true"
    }
)
class V2MapListMySqlTest {

    @Autowired
    private V2MapCatalogService catalog;

    @Autowired
    private V2MapEntityRepository maps;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void listingTwelveThenOneHundredMapsUsesOneStatementAtEitherSize() {
        maps.save(map("other-viewer", 1));
        List<V2MapSummary> expected = new ArrayList<>();
        addMaps(expected, 12);
        long small = listAndCountStatements(expected);

        addMaps(expected, 100);
        long large = listAndCountStatements(expected);

        assertThat(List.of(small, large)).as("SQL statements for 12 and 100 maps")
            .containsExactly(1L, 1L);
    }

    private void addMaps(List<V2MapSummary> expected, int total) {
        List<V2MapEntity> batch = new ArrayList<>();
        for (int i = expected.size(); i < total; i++) {
            batch.add(map("viewer", i));
        }
        for (V2MapEntity map : maps.saveAll(batch)) {
            expected.add(new V2MapSummary(map.getId(), map.getName(), map.getSongs().size(),
                map.getDifficulty(), map.getVisibility()));
        }
    }

    private V2MapEntity map(String owner, int index) {
        var song = new V2MapSongDefinition("hint", "title", "artist", List.of("answer"));
        return V2MapEntity.create("Map " + index, "", owner, "normal",
            index % 2 == 0 ? "public" : "private", false, "author-order", "single-lock",
            "advance-on-correct", 30, 2, 5, Collections.nCopies(index % 4, song));
    }

    private long listAndCountStatements(List<V2MapSummary> expected) {
        // No test transaction: each list call reads from a fresh persistence context after seeding.
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        var summaries = catalog.getMaps("viewer");
        long statements = statistics.getPrepareStatementCount();
        assertThat(summaries).containsExactlyElementsOf(expected);
        return statements;
    }
}
