package com.lshzzz.mato.service.v2;

import com.lshzzz.mato.model.v2.V2CreateMapRequest;
import com.lshzzz.mato.model.v2.V2MapDetail;
import com.lshzzz.mato.model.v2.V2MapSongPage;
import com.lshzzz.mato.model.v2.V2MapSongDefinition;
import com.lshzzz.mato.model.v2.V2MapSongSummary;
import com.lshzzz.mato.model.v2.V2MapSummary;
import com.lshzzz.mato.model.v2.persistence.V2MapEntity;
import com.lshzzz.mato.model.v2.persistence.V2MapSongEntity;
import com.lshzzz.mato.repository.V2MapEntityRepository;
import com.lshzzz.mato.repository.V2MapSongEntityRepository;
import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class V2MapCatalogService {

    private final V2MapEntityRepository mapRepository;
    private final V2MapSongEntityRepository mapSongRepository;

    public List<V2MapSummary> getMaps(String viewer) {
        String normalizedViewer = normalizeViewer(viewer);
        if (normalizedViewer == null) {
            return List.of();
        }

        return mapRepository.findSummariesByCreatedBy(normalizedViewer);
    }

    public V2MapDetail getMap(long mapId, String viewer) {
        return getMap(mapId, viewer, true);
    }

    public List<V2MapSummary> getPublicMaps(String creator) {
        return mapRepository.findPublicSummaries(normalizeViewer(creator));
    }

    public V2MapDetail getMap(long mapId, String viewer, boolean includeSongs) {
        return toDetail(getReadableMap(mapId, viewer), includeSongs);
    }

    public V2MapSongPage getMapSongs(long mapId, String viewer, String query, Integer page, Integer size) {
        V2MapEntity map = getReadableMap(mapId, viewer);
        String normalizedQuery = normalizeOptionalQuery(query);
        int normalizedPage = Math.max(0, Objects.requireNonNullElse(page, 0));
        int normalizedSize = Math.min(100, Math.max(10, Objects.requireNonNullElse(size, 25)));
        PageRequest pageRequest = PageRequest.of(normalizedPage, normalizedSize);

        Page<V2MapSongEntity> songPage = normalizedQuery == null
            ? mapSongRepository.findByMapIdAndMapCreatedByOrderBySongOrderAsc(
                map.getId(),
                map.getCreatedBy(),
                pageRequest
            )
            : mapSongRepository.searchByMapIdAndCreator(
                map.getId(),
                map.getCreatedBy(),
                normalizedQuery,
                pageRequest
            );

        return new V2MapSongPage(
            songPage.getNumber(),
            songPage.getSize(),
            songPage.getTotalElements(),
            songPage.getTotalPages(),
            normalizedQuery,
            songPage.getContent().stream()
                .map(this::toSongSummary)
                .toList()
        );
    }

    @Transactional
    public V2MapDetail createMap(V2CreateMapRequest request) {
        List<V2MapSongDefinition> songs = sanitizeSongs(request.songs());
        V2MapEntity map = V2MapEntity.create(
            sanitize(request.name()),
            Objects.requireNonNullElse(request.description(), "").trim(),
            sanitize(request.createdBy()),
            normalizeDifficulty(request.difficulty()),
            normalizeVisibility(request.visibility()),
            request.showMediaControls(),
            normalizeSongOrderMode(request.songOrderMode()),
            normalizeAnswerMode(request.answerMode()),
            normalizeRoundFlowMode(request.roundFlowMode(), request.answerMode()),
            sanitizeNonNegative(request.roundTimeLimitSeconds(), "round time limit"),
            sanitizeMinimumOne(request.skipVotesRequired(), "skip votes required"),
            sanitizeNonNegative(request.hintRevealDelaySeconds(), "hint reveal delay"),
            songs
        );
        return toDetail(mapRepository.save(map), true);
    }

    @Transactional
    public V2MapDetail updateMap(long mapId, V2CreateMapRequest request) {
        V2MapEntity map = getRequiredMap(mapId, request.createdBy());
        List<V2MapSongDefinition> songs = sanitizeSongs(request.songs());
        map.update(
            sanitize(request.name()),
            Objects.requireNonNullElse(request.description(), "").trim(),
            normalizeDifficulty(request.difficulty()),
            normalizeVisibility(request.visibility()),
            request.showMediaControls(),
            normalizeSongOrderMode(request.songOrderMode()),
            normalizeAnswerMode(request.answerMode()),
            normalizeRoundFlowMode(request.roundFlowMode(), request.answerMode()),
            sanitizeNonNegative(request.roundTimeLimitSeconds(), "round time limit"),
            sanitizeMinimumOne(request.skipVotesRequired(), "skip votes required"),
            sanitizeNonNegative(request.hintRevealDelaySeconds(), "hint reveal delay"),
            songs
        );
        return toDetail(map, true);
    }

    public V2MapSummary getSummary(long mapId, String viewer) {
        return toSummary(getRequiredMap(mapId, viewer));
    }

    @Transactional
    public void deleteMap(long mapId, String viewer) {
        mapRepository.delete(getRequiredMap(mapId, viewer));
    }

    @Transactional
    void resetForTests() {
        mapRepository.deleteAll();
    }

    private V2MapEntity getRequiredMap(long mapId, String viewer) {
        String normalizedViewer = normalizeViewer(viewer);
        if (normalizedViewer == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Map not found.");
        }

        return mapRepository.findByIdAndCreatedBy(mapId, normalizedViewer)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Map not found."));
    }

    private V2MapEntity getReadableMap(long mapId, String viewer) {
        return mapRepository.findById(mapId)
            .filter(map -> "public".equals(map.getVisibility())
                || map.getCreatedBy().equals(normalizeViewer(viewer)))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Map not found."));
    }

    private V2MapSummary toSummary(V2MapEntity map) {
        return new V2MapSummary(
            map.getId(),
            map.getName(),
            map.getSongs().size(),
            map.getDifficulty(),
            map.getVisibility()
        );
    }

    private V2MapDetail toDetail(V2MapEntity map, boolean includeSongs) {
        return new V2MapDetail(
            map.getId(),
            map.getName(),
            map.getDescription(),
            map.getCreatedBy(),
            map.getDifficulty(),
            map.getVisibility(),
            map.getSongs().size(),
            Boolean.TRUE.equals(map.getShowMediaControls()),
            coalesceSongOrderMode(map.getSongOrderMode()),
            coalesceAnswerMode(map.getAnswerMode()),
            coalesceRoundFlowMode(map.getRoundFlowMode()),
            map.getRoundTimeLimitSeconds(),
            coalesceSkipVotesRequired(map.getSkipVotesRequired()),
            map.getHintRevealDelaySeconds(),
            includeSongs
                ? map.getSongs().stream()
                    .map(this::toSongDefinition)
                    .toList()
                : List.of()
        );
    }

    private V2MapSongSummary toSongSummary(V2MapSongEntity song) {
        return new V2MapSongSummary(
            song.getId(),
            song.getSongOrder(),
            song.getClue(),
            song.getTitle(),
            song.getArtist(),
            song.getAudioSourceType(),
            song.getAudioSourceLabel(),
            Objects.requireNonNullElse(song.getClipStartSeconds(), 0),
            song.getClipEndSeconds(),
            song.getAnswers().size()
        );
    }

    private V2MapSongDefinition toSongDefinition(V2MapSongEntity song) {
        return new V2MapSongDefinition(
            song.getClue(),
            song.getTitle(),
            song.getArtist(),
            List.copyOf(song.getAnswers()),
            song.getAudioSourceType(),
            song.getAudioSourceValue(),
            song.getAudioSourceLabel(),
            Objects.requireNonNullElse(song.getClipStartSeconds(), 0),
            song.getClipEndSeconds()
        );
    }

    private String sanitize(String value) {
        String candidate = Objects.requireNonNullElse(value, "").trim();
        if (candidate.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Blank values are not allowed.");
        }
        return candidate;
    }

    private String normalizeDifficulty(String value) {
        String candidate = sanitize(value).toLowerCase();
        return switch (candidate) {
            case "easy", "normal", "hard" -> candidate;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported difficulty.");
        };
    }

    private String normalizeVisibility(String value) {
        String candidate = sanitize(value).toLowerCase();
        return switch (candidate) {
            case "public", "private" -> candidate;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported visibility.");
        };
    }

    private String normalizeViewer(String viewer) {
        String normalizedViewer = Objects.requireNonNullElse(viewer, "").trim();
        if (normalizedViewer.isBlank()) {
            return null;
        }
        return normalizedViewer;
    }

    private String normalizeOptionalQuery(String query) {
        String normalizedQuery = Objects.requireNonNullElse(query, "").trim();
        return normalizedQuery.isBlank() ? null : normalizedQuery;
    }

    private int sanitizeNonNegative(Integer value, String fieldName) {
        if (value == null || value < 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                fieldName + " must be zero or greater."
            );
        }
        return value;
    }

    private int sanitizeMinimumOne(Integer value, String fieldName) {
        if (value == null || value < 1) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                fieldName + " must be one or greater."
            );
        }
        return value;
    }

    private List<V2MapSongDefinition> sanitizeSongs(List<V2MapSongDefinition> songs) {
        List<V2MapSongDefinition> source = songs == null ? List.of() : songs;
        List<V2MapSongDefinition> sanitized = source.stream()
            .map(song -> new V2MapSongDefinition(
                sanitize(song.clue()),
                sanitize(song.title()),
                sanitize(song.artist()),
                (song.answers() == null ? List.<String>of() : song.answers()).stream()
                    .map(this::sanitize)
                    .toList(),
                normalizeAudioSourceType(song.audioSourceType()),
                sanitizeOptional(song.audioSourceValue()),
                sanitizeOptional(song.audioSourceLabel()),
                sanitizeNonNegative(Objects.requireNonNullElse(song.clipStartSeconds(), 0), "clip start"),
                sanitizeOptionalClipEnd(song.clipStartSeconds(), song.clipEndSeconds())
            ))
            .toList();

        if (sanitized.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one song is required.");
        }

        return sanitized;
    }

    private String normalizeAudioSourceType(String value) {
        String candidate = sanitizeOptional(value);
        if (candidate == null) {
            return null;
        }
        String normalized = candidate.toLowerCase();
        return switch (normalized) {
            case "youtube", "file" -> normalized;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported audio source type.");
        };
    }

    private String normalizeAnswerMode(String value) {
        String candidate = sanitize(value).toLowerCase();
        return switch (candidate) {
            case "single-lock", "multi-score" -> candidate;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported answer mode.");
        };
    }

    private String normalizeSongOrderMode(String value) {
        String candidate = sanitize(value).toLowerCase();
        return switch (candidate) {
            case "author-order", "random" -> candidate;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported song order mode.");
        };
    }

    private String normalizeRoundFlowMode(String value, String answerMode) {
        String candidate = sanitize(value).toLowerCase();
        String normalizedAnswerMode = normalizeAnswerMode(answerMode);
        String normalized = switch (candidate) {
            case "advance-on-correct", "timer-or-skip" -> candidate;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported round flow mode.");
        };

        if ("multi-score".equals(normalizedAnswerMode) && "advance-on-correct".equals(normalized)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Multi-score maps must use timer-or-skip."
            );
        }

        return normalized;
    }

    private Integer sanitizeOptionalClipEnd(Integer clipStartSeconds, Integer clipEndSeconds) {
        if (clipEndSeconds == null) {
            return null;
        }

        int normalizedEnd = sanitizeNonNegative(clipEndSeconds, "clip end");
        int normalizedStart = sanitizeNonNegative(Objects.requireNonNullElse(clipStartSeconds, 0), "clip start");

        if (normalizedEnd <= normalizedStart) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "clip end must be greater than clip start."
            );
        }

        return normalizedEnd;
    }

    private String sanitizeOptional(String value) {
        String candidate = Objects.requireNonNullElse(value, "").trim();
        return candidate.isBlank() ? null : candidate;
    }

    private String coalesceAnswerMode(String value) {
        return value == null || value.isBlank() ? "single-lock" : value;
    }

    private String coalesceSongOrderMode(String value) {
        return value == null || value.isBlank() ? "author-order" : value;
    }

    private String coalesceRoundFlowMode(String value) {
        return value == null || value.isBlank() ? "advance-on-correct" : value;
    }

    private int coalesceSkipVotesRequired(Integer value) {
        return value == null || value < 1 ? 2 : value;
    }
}
