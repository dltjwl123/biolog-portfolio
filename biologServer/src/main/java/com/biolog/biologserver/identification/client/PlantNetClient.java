package com.biolog.biologserver.identification.client;

import com.biolog.biologserver.identification.client.dto.PlantNetIdentificationResponse;
import com.biolog.biologserver.identification.config.PlantNetProperties;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.exception.PlantNetException;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class PlantNetClient {
    private final RestClient restClient;
    private final PlantNetProperties properties;

    public PlantNetClient(RestClient plantNetRestClient, PlantNetProperties properties) {
        this.restClient = plantNetRestClient;
        this.properties = properties;
    }

    public PlantNetIdentificationResponse identifyResources(
            List<org.springframework.core.io.Resource> images, List<PlantOrgan> organs) {
        if (!properties.hasApiKey()) {
            throw new PlantNetException.Configuration("Pl@ntNet API 키가 설정되지 않았습니다.");
        }
        if (images.size() != organs.size()) {
            throw new IllegalArgumentException("이미지와 식물 기관의 개수가 일치해야 합니다.");
        }

        try {
            MultiValueMap<String, Object> body = createIdentificationBody(images, organs);
            PlantNetIdentificationResponse response = restClient.post()
                    .uri(uriBuilder -> {
                        Map<String, Object> uriVariables = new LinkedHashMap<>();
                        uriVariables.put("project", properties.project());
                        uriVariables.put("apiKey", properties.key());
                        uriBuilder.path("/v2/identify/{project}")
                                .queryParam("api-key", "{apiKey}")
                                .queryParam("nb-results", properties.resultCount())
                                .queryParam("include-related-images", true)
                                .queryParam("lang", "en");
                        return uriBuilder.build(uriVariables);
                    })
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .onStatus(status -> status.value() == 404, (request, upstreamResponse) -> {
                        throw new PlantNetException.NoPlantFound();
                    })
                    .onStatus(status -> status.value() == 429, (request, upstreamResponse) -> {
                        throw new PlantNetException.QuotaExceeded(
                                upstreamResponse.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)
                        );
                    })
                    .onStatus(status -> status.value() == 401 || status.value() == 403, (request, upstreamResponse) -> {
                        throw new PlantNetException.Configuration("Pl@ntNet API 인증에 실패했습니다.");
                    })
                    .onStatus(status -> status.is4xxClientError() || status.is5xxServerError(), (request, upstreamResponse) -> {
                        throw new PlantNetException.Unavailable("Pl@ntNet API 요청을 처리하지 못했습니다.");
                    })
                    .body(PlantNetIdentificationResponse.class);

            if (response == null) {
                throw new PlantNetException.Unavailable("Pl@ntNet API가 빈 응답을 반환했습니다.");
            }
            return response;
        } catch (PlantNetException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new PlantNetException.Unavailable("Pl@ntNet API에 연결하지 못했습니다.", exception);
        }
    }

    private MultiValueMap<String, Object> createIdentificationBody(List<org.springframework.core.io.Resource> images, List<PlantOrgan> organs) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        for (int index = 0; index < images.size(); index++) {
            org.springframework.core.io.Resource image = images.get(index);
            if (image == null) {
                throw new PlantNetException.Unavailable("동정에 사용할 사진이 비어 있습니다.");
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.IMAGE_JPEG);
            headers.setContentDispositionFormData("images", "plant-" + index + ".jpg");
            body.add("images", new HttpEntity<>(image, headers));
            body.add("organs", organs.get(index).apiValue());
        }
        return body;
    }
}
