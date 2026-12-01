package com.lshzzz.mato.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.lshzzz.mato.model.song.dto.YoutubeMetaDto;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest(YoutubeMetaService.class)
class YoutubeMetaServiceTest {
	@Autowired private YoutubeMetaService service;
	@Autowired private MockRestServiceServer server;

	@Test
	void sendsTheEntireVideoUrlAsOneSinglyEncodedQueryParameter() {
		String url = "https://www.youtube.com/watch?v=ToASX6axGuw&t=30";
		server.expect(requestTo("https://noembed.com/embed?url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3DToASX6axGuw%26t%3D30"))
			.andRespond(withSuccess("""
				{"title":"Song","author_name":"Channel"}
				""", MediaType.APPLICATION_JSON));

		assertThat(service.fetchBulkMeta(List.of(url)))
			.containsExactly(new YoutubeMetaDto(url, "Song", "Channel", true));
		server.verify();
	}

	@Test
	void readsNoembedJsonServedAsJavascriptAndKeepsPerVideoFailures() {
		String missing = "https://youtu.be/unavailable";
		String available = "https://youtu.be/ToASX6axGuw";
		MediaType type = MediaType.parseMediaType("text/javascript; charset=utf-8");
		server.expect(anything()).andRespond(withSuccess("""
			{"error":"Not Found"}
			""", type));
		server.expect(anything()).andRespond(withSuccess("""
			{"title":"가수 - 노래 (Official Video)","author_name":"Channel","type":"video"}
			""", type));

		assertThat(service.fetchBulkMeta(List.of(missing, available))).containsExactly(
			new YoutubeMetaDto(missing, null, null, false),
			new YoutubeMetaDto(available, "노래", "가수", true)
		);
		server.verify();
	}
}
