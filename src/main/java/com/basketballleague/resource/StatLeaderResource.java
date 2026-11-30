package com.basketballleague.resource;

import static com.basketballleague.resource.PageLimits.MAX_PAGE_SIZE;

import com.basketballleague.dto.StatLeaderResponse;
import com.basketballleague.service.StatLeaderService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

/**
 * Season scoring leaders under {@code /api/seasons/{seasonId}/leaders}. Returns up to {@code limit} players
 * (default 10) ranked by points per game (PPG) from confirmed games.
 */
@Path("seasons/{seasonId}/leaders")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class StatLeaderResource {

    static final String DEFAULT_LIMIT = "10";

    private final StatLeaderService statLeaderService;

    /** Required by CDI to create the client proxy; never used to serve calls. */
    protected StatLeaderResource() {
        this.statLeaderService = null;
    }

    @Inject
    public StatLeaderResource(StatLeaderService statLeaderService) {
        this.statLeaderService = statLeaderService;
    }

    @GET
    public List<StatLeaderResponse> getScoringLeaders(
            @PathParam("seasonId") @Positive long seasonId,
            @QueryParam("limit") @DefaultValue(DEFAULT_LIMIT) @Min(1) @Max(MAX_PAGE_SIZE) int limit) {
        return statLeaderService.findScoringLeaders(seasonId, limit);
    }
}
