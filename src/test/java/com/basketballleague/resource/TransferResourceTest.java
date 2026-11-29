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
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class TransferResourceTest {

    @Test
    void postTransferReturns201WithLocationHeader() {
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

        final UriInfo uriInfo = mock(UriInfo.class);
        when(uriInfo.getBaseUriBuilder()).thenReturn(UriBuilder.fromUri("http://localhost:8080/api/"));

        final Response response = resource.transferPlayer(10L, request, uriInfo);

        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(response.getLocation().toString()).isEqualTo("http://localhost:8080/api/transfers/7");
        assertThat(response.getEntity()).isEqualTo(created);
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
