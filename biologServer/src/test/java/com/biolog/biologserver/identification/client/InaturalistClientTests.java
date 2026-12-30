package com.biolog.biologserver.identification.client;

import com.biolog.biologserver.identification.exception.InaturalistException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;

class InaturalistClientTests {
    private MockRestServiceServer server;
    private InaturalistClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();
        server = MockRestServiceServer.bindTo(restClientBuilder).build();
        client = new InaturalistClient(restClientBuilder.baseUrl("https://inaturalist.test").build());
    }

    @Test
    void returnsKoreanNameFromExactScientificNameMatch() {
        server.expect(requestTo("https://inaturalist.test/v1/taxa?q=Acer%20palmatum&locale=ko&per_page=10"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "results": [
                            {
                              "id": 1,
                              "name": "Acer palmatum var. dissectum",
                              "preferred_common_name": "단풍나무 품종"
                            },
                            {
                              "id": 1466300,
                              "name": "Acer palmatum",
                              "rank": "complex",
                              "preferred_common_name": "단풍나무 복합체"
                            },
                            {
                              "id": 72598,
                              "name": "Acer palmatum",
                              "rank": "species",
                              "preferred_common_name": "단풍나무"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        Optional<InaturalistClient.KoreanNameResult> result =
                client.findKoreanName("Acer palmatum");

        assertTrue(result.isPresent());
        assertEquals(72598, result.orElseThrow().taxonId());
        assertEquals("단풍나무", result.orElseThrow().koreanName());
        server.verify();
    }

    @Test
    void ignoresSimilarTaxaAndBlankCommonNames() {
        server.expect(requestTo(containsString("/v1/taxa")))
                .andRespond(withSuccess("""
                        {
                          "results": [
                            {
                              "id": 1,
                              "name": "Acer palmatum var. dissectum",
                              "preferred_common_name": "단풍나무 품종"
                            },
                            {
                              "id": 72598,
                              "name": "Acer palmatum",
                              "preferred_common_name": " "
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        assertTrue(client.findKoreanName("Acer palmatum").isEmpty());
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({
            "Acer, genus, 단풍나무속, 47727",
            "Rosaceae, family, 장미과, 47148",
            "Rosales, order, 장미목, 47132"
    })
    void returnsKoreanNamesForHigherTaxonomicRanks(
            String scientificName, String rank, String koreanName, long taxonId
    ) {
        server.expect(requestTo("https://inaturalist.test/v1/taxa?q="
                        + scientificName + "&locale=ko&per_page=10"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":1,"name":"%s unrelated","rank":"species","preferred_common_name":"다른 종"},
                          {"id":%d,"name":"%s","rank":"%s","preferred_common_name":"%s"}
                        ]}
                        """.formatted(scientificName, taxonId, scientificName, rank, koreanName),
                        MediaType.APPLICATION_JSON));

        InaturalistClient.KoreanNameResult result = client.findKoreanName(scientificName).orElseThrow();

        assertEquals(taxonId, result.taxonId());
        assertEquals(koreanName, result.koreanName());
        server.verify();
    }

    @Test
    void ignoresHigherTaxaWithoutAnExactMatchOrCommonName() {
        server.expect(requestTo(containsString("q=Rosaceae")))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":1,"name":"Rosales","rank":"order","preferred_common_name":"장미목"},
                          {"id":47148,"name":"Rosaceae","rank":"family","preferred_common_name":null}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        assertTrue(client.findKoreanName("Rosaceae").isEmpty());
        server.verify();
    }

    @Test
    void queriesAnUnspecifiedGenusAndDoesNotChooseItsNamesakeSection() {
        server.expect(requestTo("https://inaturalist.test/v1/taxa?q=Hydrangea&locale=ko&per_page=10"))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":1530243,"name":"Hydrangea","rank":"section","preferred_common_name":"다른 분류명"},
                          {"id":83157,"name":"Hydrangea","rank":"genus","preferred_common_name":"수국속"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        InaturalistClient.KoreanNameResult result = client.findKoreanName("Hydrangea spp.").orElseThrow();

        assertEquals(83157, result.taxonId());
        assertEquals("수국속", result.koreanName());
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({
            "Acer palmatum var. dissectum, Acer%20palmatum%20dissectum, Acer palmatum dissectum, variety, 공작단풍",
            "Pinus nigra subsp. laricio, Pinus%20nigra%20laricio, Pinus nigra laricio, subspecies, 아종 이름",
            "Fagus sylvatica f. purpurea, Fagus%20sylvatica%20purpurea, Fagus sylvatica purpurea, form, 품종 이름"
    })
    void matchesCanonicalInfraspecificNamesAtTheRequestedRank(
            String original, String encodedQuery, String canonical, String rank, String koreanName
    ) {
        server.expect(requestTo("https://inaturalist.test/v1/taxa?q=" + encodedQuery + "&locale=ko&per_page=10"))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":1,"name":"%s","rank":"species","preferred_common_name":"잘못된 단계"},
                          {"id":2,"name":"%s","rank":"%s","preferred_common_name":"%s"}
                        ]}
                        """.formatted(canonical, canonical, rank, koreanName), MediaType.APPLICATION_JSON));

        InaturalistClient.KoreanNameResult result = client.findKoreanName(original).orElseThrow();

        assertEquals(2, result.taxonId());
        assertEquals(koreanName, result.koreanName());
        server.verify();
    }

    @Test
    void doesNotReplaceAnUnmatchedVarietyWithTheParentSpecies() {
        server.expect(requestTo(containsString("q=Acer%20palmatum%20dissectum")))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":63512,"name":"Acer palmatum","rank":"species","preferred_common_name":"단풍나무"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        assertTrue(client.findKoreanName("Acer palmatum var. dissectum").isEmpty());
        server.verify();
    }

    @Test
    void doesNotUseAComplexNameWhenAnExactSpeciesHasNoCommonName() {
        server.expect(requestTo(containsString("q=Acer%20palmatum")))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":1466300,"name":"Acer palmatum","rank":"complex","preferred_common_name":"단풍나무 복합체"},
                          {"id":63512,"name":"Acer palmatum","rank":"species","preferred_common_name":null}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        assertTrue(client.findKoreanName("Acer palmatum").isEmpty());
        server.verify();
    }

    @Test
    void mapsRateLimitResponseToLookupFailure() {
        server.expect(requestTo(containsString("/v1/taxa")))
                .andRespond(withTooManyRequests());

        assertThrows(
                InaturalistException.class,
                () -> client.findKoreanName("Acer palmatum")
        );
        server.verify();
    }

    @Test
    void sendsSpeciesActiveAndKoreanLocaleForAutocomplete() {
        server.expect(requestTo(containsString("/v1/taxa/autocomplete")))
                .andExpect(requestTo(containsString("q=Japanese%20maple")))
                .andExpect(requestTo(containsString("rank=species")))
                .andExpect(requestTo(containsString("is_active=true")))
                .andExpect(requestTo(containsString("taxon_id=47126")))
                .andExpect(requestTo(containsString("locale=ko")))
                .andExpect(requestTo(containsString("per_page=10")))
                .andRespond(withSuccess("""
                        {"results":[{"id":72598,"name":"Acer palmatum","rank":"species","is_active":true}]}
                        """, MediaType.APPLICATION_JSON));

        assertEquals(72598, client.autocomplete("Japanese maple", "ko", 10).getFirst().id());
        server.verify();
    }

    @Test
    void fetchesEnglishTaxonDetailsInOneRequest() {
        server.expect(requestTo(containsString("/v1/taxa/1%2C2")))
                .andExpect(requestTo(containsString("locale=en")))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":1,"name":"Acer palmatum","preferred_common_name":"Japanese maple"},
                          {"id":2,"name":"Ginkgo biloba","preferred_common_name":"ginkgo"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        assertEquals(2, client.findByIds(List.of(1L, 2L), "en").size());
        server.verify();
    }
}
