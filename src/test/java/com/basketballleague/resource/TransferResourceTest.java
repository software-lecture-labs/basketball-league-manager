package com.basketballleague.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.basketballleague.dto.PageResponse;
import com.basketballleague.dto.TeamResponse;
import com.basketballleague.dto.TransferPlayerRequest;
import com.basketballleague.dto.TransferResponse;
import com.basketballleague.service.TransferService;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class TransferResourceTest {

    @Test
    void postTransferReturns201WithoutLocationHeader() {
        final TransferService service = mock(TransferService.class);
        final PlayerTransferResource resource = new PlayerTransferResource(service);
        final TransferPlayerRequest request = new TransferPlayerRequest(2L, 23);
        final TransferResponse created = new TransferResponse(
                7L,
                10L,
                "Shane Larkin",
                new TeamResponse(1L, "Anadolu Efes", "İstanbul"),
                new TeamResponse(2L, "Fenerbahçe", "İstanbul"),
                23,
                Instant.parse("2026-11-29T12:00:00Z"));
        when(service.transferPlayer(10L, request)).thenReturn(created);

        final Response response = resource.transferPlayer(10L, request);

        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(response.getLocation()).isNull();
        assertThat(response.getEntity()).isEqualTo(created);
    }

    @Test
    void getPlayerTransfersDelegatesToServiceWithThePlayerAndPage() {
        final TransferService service = mock(TransferService.class);
        final PlayerTransferResource resource = new PlayerTransferResource(service);
        final PageResponse<TransferResponse> expected = new PageResponse<>(List.of(), 2, 10, 0);
        when(service.listPlayerTransfers(10L, 2, 10)).thenReturn(expected);

        assertThat(resource.listPlayerTransfers(10L, 2, 10)).isEqualTo(expected);
    }

    @Test
    void getTransfersDelegatesToService() {
        final TransferService service = mock(TransferService.class);
        final TransferResource resource = new TransferResource(service);
        final PageResponse<TransferResponse> expected = new PageResponse<>(List.of(), 0, 20, 0);
        when(service.listTransfers(0, 20)).thenReturn(expected);

        assertThat(resource.listTransfers(0, 20)).isEqualTo(expected);
    }
}
