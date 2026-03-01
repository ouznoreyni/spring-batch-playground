package sn.noreyni.springbatchplayground.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import sn.noreyni.springbatchplayground.dto.GenerateRangeResponse;
import sn.noreyni.springbatchplayground.dto.RangeStatusResponse;
import sn.noreyni.springbatchplayground.enums.RangeStatus;
import sn.noreyni.springbatchplayground.exception.RangeLockedException;
import sn.noreyni.springbatchplayground.exception.RangeOverlapException;
import sn.noreyni.springbatchplayground.service.MsisdnGenerationService;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@WebFluxTest(MsisdnRangeController.class)
class MsisdnRangeControllerTest {

    @Autowired
    private WebTestClient webClient;

    @MockitoBean
    private MsisdnGenerationService generationService;

    @Test
    @DisplayName("POST /generate - should return 202 Accepted")
    void shouldReturn202() {
        UUID id = UUID.randomUUID();
        var response = new GenerateRangeResponse(
                id, "Range_7700", 21, 210000000L, 210099999L,
                RangeStatus.LOADING, 100000, 0, 0,
                OffsetDateTime.now(), OffsetDateTime.now(), null
        );

        when(generationService.generateRange(any(), any()))
                .thenReturn(Mono.just(response));

        webClient.post()
                .uri("/api/msisdn-ranges/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                          "blockName": "Range_7700",
                          "nationalDestinationCode": "21",
                          "startSubscriberNumber": "0000000",
                          "endSubscriberNumber": "0099999"
                        }
                        """)
                .exchange()
                .expectStatus().isAccepted()
                .expectBody()
                .jsonPath("$.id").isEqualTo(id.toString())
                .jsonPath("$.status").isEqualTo("LOADING")
                .jsonPath("$.totalCount").isEqualTo(100000);
    }

    @Test
    @DisplayName("POST /generate - should return 400 for missing blockName")
    void shouldReturn400ForMissingBlockName() {
        webClient.post()
                .uri("/api/msisdn-ranges/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                          "nationalDestinationCode": "21",
                          "startSubscriberNumber": "0000000",
                          "endSubscriberNumber": "0099999"
                        }
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("POST /generate - should return 409 on overlap")
    void shouldReturn409OnOverlap() {
        when(generationService.generateRange(any(), any()))
                .thenReturn(Mono.error(new RangeOverlapException("Overlap detected")));

        webClient.post()
                .uri("/api/msisdn-ranges/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                          "blockName": "Range_7700",
                          "nationalDestinationCode": "21",
                          "startSubscriberNumber": "0000000",
                          "endSubscriberNumber": "0099999"
                        }
                        """)
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    @Test
    @DisplayName("POST /generate - should return 409 when locked")
    void shouldReturn409WhenLocked() {
        when(generationService.generateRange(any(), any()))
                .thenReturn(Mono.error(new RangeLockedException("Range locked")));

        webClient.post()
                .uri("/api/msisdn-ranges/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                          "blockName": "Range_7700",
                          "nationalDestinationCode": "21",
                          "startSubscriberNumber": "0000000",
                          "endSubscriberNumber": "0099999"
                        }
                        """)
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    @Test
    @DisplayName("GET /{id}/status - should return range status")
    void shouldReturnStatus() {
        UUID id = UUID.randomUUID();
        var response = new RangeStatusResponse(id, "Range_7700", RangeStatus.LOADING, 100000, 50000, 50.0);

        when(generationService.getRangeStatus(id))
                .thenReturn(Mono.just(response));

        webClient.get()
                .uri("/api/msisdn-ranges/{id}/status", id)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("LOADING")
                .jsonPath("$.progressPercentage").isEqualTo(50.0);
    }
}
