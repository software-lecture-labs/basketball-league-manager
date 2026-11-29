package com.basketballleague.resource;

import static com.basketballleague.resource.PageLimits.DEFAULT_PAGE_SIZE;
import static com.basketballleague.resource.PageLimits.MAX_PAGE;
import static com.basketballleague.resource.PageLimits.MAX_PAGE_SIZE;

import com.basketballleague.dto.PageResponse;
import com.basketballleague.dto.TransferResponse;
import com.basketballleague.service.TransferService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * League-wide transfer history under {@code /api/transfers}. The contract is in {@code docs/api.md}.
 */
@Path("transfers")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class TransferResource {

    private final TransferService transferService;

    /** Required by CDI to create the client proxy; never used to serve calls. */
    protected TransferResource() {
        this.transferService = null;
    }

    @Inject
    public TransferResource(TransferService transferService) {
        this.transferService = transferService;
    }

    @GET
    public PageResponse<TransferResponse> listTransfers(
            @QueryParam("page") @DefaultValue("0") @Min(0) @Max(MAX_PAGE) int page,
            @QueryParam("size") @DefaultValue(DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return transferService.listTransfers(page, size);
    }
}
