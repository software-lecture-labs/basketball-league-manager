package com.basketballleague.resource;

import static com.basketballleague.resource.PageLimits.DEFAULT_PAGE_SIZE;
import static com.basketballleague.resource.PageLimits.MAX_PAGE;
import static com.basketballleague.resource.PageLimits.MAX_PAGE_SIZE;

import com.basketballleague.dto.PageResponse;
import com.basketballleague.dto.TransferPlayerRequest;
import com.basketballleague.dto.TransferResponse;
import com.basketballleague.service.TransferService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.net.URI;

/**
 * Player transfer endpoints under {@code /api/players/{playerId}/transfers}. The contract is in {@code docs/api.md}.
 */
@Path("players/{playerId}/transfers")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PlayerTransferResource {

    private static final String PLAYER_ID = "playerId";

    private final TransferService transferService;

    /** Required by CDI to create the client proxy; never used to serve calls. */
    protected PlayerTransferResource() {
        this.transferService = null;
    }

    @Inject
    public PlayerTransferResource(TransferService transferService) {
        this.transferService = transferService;
    }

    @GET
    public PageResponse<TransferResponse> listPlayerTransfers(
            @PathParam(PLAYER_ID) @Positive long playerId,
            @QueryParam("page") @DefaultValue("0") @Min(0) @Max(MAX_PAGE) int page,
            @QueryParam("size") @DefaultValue(DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return transferService.listPlayerTransfers(playerId, page, size);
    }

    @POST
    public Response transferPlayer(
            @PathParam(PLAYER_ID) @Positive long playerId,
            @NotNull @Valid TransferPlayerRequest request,
            @Context UriInfo uriInfo) {
        final TransferResponse created = transferService.transferPlayer(playerId, request);
        final URI location = uriInfo.getBaseUriBuilder()
                .path("transfers")
                .path(Long.toString(created.id()))
                .build();
        return Response.created(location).entity(created).build();
    }
}
