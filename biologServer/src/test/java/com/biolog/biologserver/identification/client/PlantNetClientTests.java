package com.biolog.biologserver.identification.client;

import com.biolog.biologserver.identification.config.PlantNetProperties;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.exception.PlantNetException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PlantNetClientTests {
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://plantnet.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final PlantNetClient client = new PlantNetClient(builder.build(),
            new PlantNetProperties("https://plantnet.test", "test-key", "all", 10));

    @Test
    void postsImageFilesAndOrgansAndReadsRelatedImages() {
        server.expect(requestTo("https://plantnet.test/v2/identify/all?api-key=test-key&nb-results=10&include-related-images=true&lang=en"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(request -> {
                    assertTrue(MediaType.MULTIPART_FORM_DATA.isCompatibleWith(request.getHeaders().getContentType()));
                    String body = ((MockClientHttpRequest) request).getBodyAsString();
                    assertTrue(body.contains("name=\"images\"; filename=\"plant-0.jpg\""));
                    assertTrue(body.contains("name=\"images\"; filename=\"plant-1.jpg\""));
                    assertTrue(body.contains("leaf-bytes"));
                    assertTrue(body.contains("flower-bytes"));
                    assertTrue(body.contains("name=\"organs\"\r\nContent-Type: text/plain"));
                    assertTrue(body.contains("\r\n\r\nleaf\r\n"));
                    assertTrue(body.contains("\r\n\r\nflower\r\n"));
                    assertFalse(body.contains("https://images.test"));
                })
                .andRespond(withSuccess("""
                        {"results":[{"score":0.8,"species":{"scientificName":"Acer palmatum"},
                        "images":[{"organ":"leaf","author":"Botanist","license":"CC BY-SA",
                        "citation":"Photo credit","url":{"s":"https://photos.test/s.jpg",
                        "m":"https://photos.test/m.jpg","o":"https://photos.test/o.jpg"}}]}]}
                        """, MediaType.APPLICATION_JSON));

        var response = client.identifyResources(
                List.of(
                        new org.springframework.core.io.ByteArrayResource("leaf-bytes".getBytes(StandardCharsets.UTF_8)),
                        new org.springframework.core.io.ByteArrayResource("flower-bytes".getBytes(StandardCharsets.UTF_8))
                ),
                List.of(PlantOrgan.LEAF, PlantOrgan.FLOWER)
        );

        var image = response.results().getFirst().images().getFirst();
        assertEquals("leaf", image.organ());
        assertEquals("Botanist", image.author());
        assertEquals("CC BY-SA", image.license());
        assertEquals("Photo credit", image.citation());
        assertEquals("https://photos.test/o.jpg", image.url().originalUrl());
        server.verify();
    }

    @Test
    void preservesQuotaErrorHandlingOnPost() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(PlantNetException.QuotaExceeded.class,
                () -> client.identifyResources(List.of(new org.springframework.core.io.ByteArrayResource(new byte[]{1})), List.of(PlantOrgan.LEAF)));
        server.verify();
    }

    @Test
    void acceptsResponsesWithoutRelatedImages() {
        server.expect(method(HttpMethod.POST)).andRespond(withSuccess("{\"results\":[]}", MediaType.APPLICATION_JSON));
        assertTrue(client.identifyResources(List.of(new org.springframework.core.io.ByteArrayResource(new byte[]{1})), List.of(PlantOrgan.LEAF)).results().isEmpty());
        server.verify();
    }

    @Test
    void rejectsMissingApiKeyBeforeSendingImages() {
        PlantNetClient unconfiguredClient = new PlantNetClient(
                RestClient.create("https://plantnet.test"),
                new PlantNetProperties("https://plantnet.test", "", "all", 10)
        );
        assertThrows(PlantNetException.Configuration.class,
                () -> unconfiguredClient.identifyResources(
                        List.of(new org.springframework.core.io.ByteArrayResource(new byte[]{1})),
                        List.of(PlantOrgan.LEAF)
                ));
    }

    @Test
    void mapsPlantNotFoundResponse() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThrows(PlantNetException.NoPlantFound.class,
                () -> client.identifyResources(
                        List.of(new org.springframework.core.io.ByteArrayResource(new byte[]{1})),
                        List.of(PlantOrgan.LEAF)
                ));
        server.verify();
    }

    @Test
    void mapsUpstreamServerError() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThrows(PlantNetException.Unavailable.class,
                () -> client.identifyResources(
                        List.of(new org.springframework.core.io.ByteArrayResource(new byte[]{1})),
                        List.of(PlantOrgan.LEAF)
                ));
        server.verify();
    }
}
