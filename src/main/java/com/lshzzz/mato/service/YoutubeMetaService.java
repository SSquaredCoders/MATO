package com.lshzzz.mato.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lshzzz.mato.model.song.dto.YoutubeMetaDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class YoutubeMetaService {

	private final RestTemplate restTemplate;

	public YoutubeMetaService(RestTemplateBuilder builder, ObjectMapper objectMapper) {
		// Noembed serves its JSON payload as text/javascript.
		var json = new MappingJackson2HttpMessageConverter(objectMapper);
		json.setSupportedMediaTypes(List.of(MediaType.APPLICATION_JSON, new MediaType("text", "javascript")));
		this.restTemplate = builder.messageConverters(json).build();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record NoembedResponse(String title, @JsonProperty("author_name") String authorName) {}

	public List<YoutubeMetaDto> fetchBulkMeta(List<String> urls) {
		return urls.stream()
			.map(this::fetchMeta)
			.collect(Collectors.toList());
	}

	private YoutubeMetaDto fetchMeta(String url) {
		if (url == null || url.isBlank()) {
			return new YoutubeMetaDto(url, null, null, false);
		}
		try {
			String normalizedUrl = url.startsWith("http") ? url : "https://" + url;
			URI apiUri = URI.create("https://noembed.com/embed?url=" + URLEncoder.encode(normalizedUrl, StandardCharsets.UTF_8));
			NoembedResponse response = restTemplate.getForObject(apiUri, NoembedResponse.class);

			if (response == null || response.title() == null || response.title().isBlank()) {
				log.warn("Noembed returned no video title");
				return new YoutubeMetaDto(url, null, null, false);
			}

			String rawTitle = response.title();
			String authorName = response.authorName();

			// "Artist - Title" 패턴 파싱
			String parsedTitle = rawTitle;
			String parsedArtist = authorName;

			if (rawTitle.contains(" - ")) {
				String[] parts = rawTitle.split(" - ", 2);
				parsedArtist = parts[0].trim();
				parsedTitle = parts[1].trim();
			}

			// 제목에서 (Official Video) 같은 불필요한 태그 제거
			parsedTitle = parsedTitle
				.replaceAll("\\s*\\(Official.*?\\)", "")
				.replaceAll("\\s*\\[Official.*?\\]", "")
				.replaceAll("\\s*\\(MV\\)", "")
				.replaceAll("\\s*\\(M/V\\)", "")
				.replaceAll("\\s*MV$", "")
				.replaceAll("\\s*M/V$", "")
				.trim();

			return new YoutubeMetaDto(normalizedUrl, parsedTitle, parsedArtist, true);
		} catch (RestClientResponseException e) {
			log.warn("Noembed metadata request returned HTTP {}", e.getStatusCode().value());
		} catch (RestClientException e) {
			log.warn("Noembed metadata lookup failed ({})", e.getClass().getSimpleName());
		}
		return new YoutubeMetaDto(url, null, null, false);
	}
}
